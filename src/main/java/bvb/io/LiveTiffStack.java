/*-
 * #%L
 * browsing large volumetric data
 * %%
 * Copyright (C) 2025 - 2026 Cell Biology, Neurobiology and Biophysics Department of Utrecht University.
 * %%
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */
package bvb.io;

import static net.imglib2.img.basictypeaccess.AccessFlags.VOLATILE;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import net.imglib2.FinalDimensions;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.Volatile;
import net.imglib2.cache.CacheLoader;
import net.imglib2.cache.img.CachedCellImg;
import net.imglib2.cache.ref.SoftRefLoaderCache;
import net.imglib2.cache.ref.WeakRefVolatileCache;
import net.imglib2.cache.volatiles.CacheHints;
import net.imglib2.cache.volatiles.CreateInvalid;
import net.imglib2.cache.volatiles.LoadingStrategy;
import net.imglib2.cache.volatiles.VolatileCache;
import net.imglib2.img.basictypeaccess.AccessFlags;
import net.imglib2.img.basictypeaccess.ArrayDataAccessFactory;
import net.imglib2.img.basictypeaccess.volatiles.VolatileArrayDataAccess;
import net.imglib2.img.basictypeaccess.volatiles.array.VolatileByteArray;
import net.imglib2.img.basictypeaccess.volatiles.array.VolatileFloatArray;
import net.imglib2.img.basictypeaccess.volatiles.array.VolatileShortArray;
import net.imglib2.img.cell.Cell;
import net.imglib2.img.cell.CellGrid;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.integer.UnsignedByteType;
import net.imglib2.type.numeric.integer.UnsignedShortType;
import net.imglib2.type.numeric.real.FloatType;

import bdv.AbstractViewerSetupImgLoader;
import bdv.ViewerImgLoader;
import bdv.cache.CacheControl;
import bdv.cache.SharedQueue;
import bdv.img.cache.CreateInvalidVolatileCell;
import bdv.img.cache.VolatileCachedCellImg;
import bdv.spimdata.SequenceDescriptionMinimal;
import bdv.util.volatiles.VolatileTypeMatcher;
import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.io.FileInfo;
import ij.io.Opener;
import ij.io.TiffDecoder;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.sequence.BasicViewSetup;
import mpicbg.spim.data.generic.sequence.ImgLoaderHint;
import mpicbg.spim.data.registration.ViewRegistration;
import mpicbg.spim.data.registration.ViewRegistrations;
import mpicbg.spim.data.sequence.Channel;
import mpicbg.spim.data.sequence.FinalVoxelDimensions;
import mpicbg.spim.data.sequence.TimePoint;
import mpicbg.spim.data.sequence.TimePoints;

/**
 * A z-stack that is still being written to disk as a series of TIFF files,
 * each holding {@code planesPerFile} consecutive z-planes (the last one may hold fewer).
 * The final XYZ size is known in advance.
 * <p>
 * How it shows data while it arrives in BVV, without any GPU cache invalidation:
 * <ul>
 * <li>one cache cell = one file (nx × ny × planesPerFile);</li>
 * <li>while file k is not complete, requests for cell k are answered with
 * {@link LoadingStrategy#DONTLOAD}: the volatile cache hands out its invalid placeholder
 * and nothing is put on the fetch queue;</li>
 * <li>BVV marks GPU tiles that touch invalid cells as INCOMPLETE, keeps repainting
 * and refills them on every pass ({@code TextureCache}, {@code VolumeBlocks.makeLut});</li>
 * <li>a watcher thread marks file k ready once it is complete; the next request
 * for cell k uses the normal VOLATILE strategy, the cell is loaded and the GPU tile completes.</li>
 * </ul>
 * Never let a cell of a not-yet-ready file become VALID in the volatile cache:
 * once uploaded as a COMPLETE tile, BVV will not refill it. That is why the
 * non-volatile SetupLoader.getImage path uses a separate cache.
 */
public class LiveTiffStack implements ViewerImgLoader, AutoCloseable
{
	/** file states **/
	static final int WAITING = 0, READY = 1, FAILED = 2;

	final long nx, ny, nz;

	final int planesPerFile;

	final int nFiles;

	/** 8, 16 or 32 (float) **/
	final int bitDepth;

	final IntFunction< File > fileForIndex;

	final CellGrid grid;

	final AtomicIntegerArray state;

	/** voxel size for the spimdata (x,y,z) **/
	final double[] voxelSize;

	final String voxelUnit;

	final SharedQueue queue;

	@SuppressWarnings( "rawtypes" )
	final NativeType type;

	@SuppressWarnings( "rawtypes" )
	final Volatile vtype;

	/** backing cache of the volatile image: only ever loads cells of READY files **/
	@SuppressWarnings( "rawtypes" )
	final CachedCellImg img;

	/** for SetupLoader.getImage: separate cache, may hold zeros for files that were not ready **/
	@SuppressWarnings( "rawtypes" )
	final CachedCellImg imgNonVolatile;

	@SuppressWarnings( "rawtypes" )
	final VolatileCache vcache;

	@SuppressWarnings( "rawtypes" )
	final VolatileCachedCellImg vimg;

	final SetupLoader setupLoader;

	/** watcher **/
	final ScheduledExecutorService watcher;

	final long[] lastSize;

	final long[] stableSince;

	/** how long a file size must stay unchanged before checking it as complete (unless the next file already exists) **/
	long stableMillis = 1000;

	final AtomicBoolean started = new AtomicBoolean( false );

	final List< IntConsumer > fileReadyListeners = new CopyOnWriteArrayList<>();

	final List< Runnable > completeListeners = new CopyOnWriteArrayList<>();

	private static final CacheHints DONTLOAD = new CacheHints( LoadingStrategy.DONTLOAD, 0, false );

	/**
	 * @param fileForIndex
	 *            0-based file index → file (e.g. {@code k -> new File(dir, String.format("tiff%03d.tif", k + 1))})
	 * @param nx
	 *  		  final stack size in X 
	 * @param ny
	 *  		  final stack size in Y
	 * @param nz
	 *  		  final stack size in Z 
	 * @param planesPerFile
	 *            z-planes per file (the last file may hold fewer)
	 * @param bitDepth
	 *            8, 16 or 32 (float)
	 * @param voxelSize
	 *            voxel size x,y,z (or null for 1,1,1)
	 * @param voxelUnit
	 *            unit of voxel size (or null for "pixel")
	 */
	@SuppressWarnings( { "unchecked", "rawtypes" } )
	public LiveTiffStack( final IntFunction< File > fileForIndex,
			final long nx, final long ny, final long nz,
			final int planesPerFile, final int bitDepth,
			final double[] voxelSize, final String voxelUnit )
	{
		if ( nx * ny * planesPerFile > Integer.MAX_VALUE )
			throw new IllegalArgumentException( "One file (" + nx + "x" + ny + "x" + planesPerFile + ") does not fit in a single Java array." );

		this.fileForIndex = fileForIndex;
		this.nx = nx;
		this.ny = ny;
		this.nz = nz;
		this.planesPerFile = planesPerFile;
		this.nFiles = ( int ) ( ( nz + planesPerFile - 1 ) / planesPerFile );
		this.bitDepth = bitDepth;
		this.voxelSize = voxelSize == null ? new double[] { 1, 1, 1 } : voxelSize.clone();
		this.voxelUnit = voxelUnit == null ? "pixel" : voxelUnit;

		switch ( bitDepth )
		{
		case 8:
			type = new UnsignedByteType();
			break;
		case 16:
			type = new UnsignedShortType();
			break;
		case 32:
			type = new FloatType();
			break;
		default:
			throw new IllegalArgumentException( "Unsupported bit depth " + bitDepth + " (8, 16 or 32 only)." );
		}
		vtype = ( Volatile ) VolatileTypeMatcher.getVolatileTypeForType( type );

		state = new AtomicIntegerArray( nFiles );
		lastSize = new long[ nFiles ];
		stableSince = new long[ nFiles ];

		// one cell = one file
		grid = new CellGrid( new long[] { nx, ny, nz }, new int[] { ( int ) nx, ( int ) ny, planesPerFile } );

		final VolatileArrayDataAccess accessType = ( VolatileArrayDataAccess ) ArrayDataAccessFactory.get( type, AccessFlags.setOf( VOLATILE ) );

		// backing cache for the volatile image
		final CacheLoader< Long, Cell > loader = index -> loadCell( index, false );
		img = new CachedCellImg( grid, type, new SoftRefLoaderCache< Long, Cell >().withLoader( loader ), accessType );

		// separate cache for non-volatile access
		final CacheLoader< Long, Cell > loaderNV = index -> loadCell( index, true );
		imgNonVolatile = new CachedCellImg( grid, type, new SoftRefLoaderCache< Long, Cell >().withLoader( loaderNV ), accessType );

		// volatile image, gated by file state
		final int numThreads = Math.max( 2, Math.min( nFiles, Runtime.getRuntime().availableProcessors() / 2 ) );
		queue = new SharedQueue( numThreads, 1 );
		final CreateInvalid createInvalid = CreateInvalidVolatileCell.get( grid, ( NativeType ) vtype, false );
		vcache = new WeakRefVolatileCache<>( img.getCache(), queue, createInvalid );
		final VolatileCachedCellImg.Get< Cell > gated = ( index, hints ) ->
			( Cell ) vcache.unchecked().get( index, state.get( fileIndexOfCell( index ) ) == READY ? hints : DONTLOAD );
		vimg = new LiveVolatileCachedCellImg( grid, ( NativeType ) vtype, new CacheHints( LoadingStrategy.VOLATILE, 0, false ), gated );

		setupLoader = new SetupLoader( type, vtype );

		watcher = Executors.newSingleThreadScheduledExecutor( r -> {
			final Thread t = new Thread( r, "BVB-live-tiff-watcher" );
			t.setDaemon( true );
			return t;
		} );
	}

	/** Convenience constructor: files named by a String.format pattern in a folder,
	 * e.g. pattern "tiff%03d.tif" and firstIndex 1 → tiff001.tif, tiff002.tif, ... **/
	public LiveTiffStack( final File folder, final String pattern, final int firstIndex,
			final long nx, final long ny, final long nz,
			final int planesPerFile, final int bitDepth,
			final double[] voxelSize, final String voxelUnit )
	{
		this( k -> new File( folder, String.format( pattern, k + firstIndex ) ), nx, ny, nz, planesPerFile, bitDepth, voxelSize, voxelUnit );
	}

	/** starts polling the folder every pollMillis **/
	public LiveTiffStack start( final long pollMillis )
	{
		if ( !started.compareAndSet( false, true ) )
			return this;
		watcher.scheduleWithFixedDelay( this::poll, 0, pollMillis, TimeUnit.MILLISECONDS );
		return this;
	}

	@Override
	public void close()
	{
		watcher.shutdownNow();
	}

	public void setStableMillis( final long stableMillis )
	{
		this.stableMillis = stableMillis;
	}

	/** called (on the watcher thread) with the 0-based index of each file that becomes visible **/
	public void addFileReadyListener( final IntConsumer l )
	{
		fileReadyListeners.add( l );
	}

	/** called (on the watcher thread) once all files are ready (or failed) **/
	public void addCompleteListener( final Runnable l )
	{
		completeListeners.add( l );
	}

	public int numFiles()
	{
		return nFiles;
	}

	public int numFilesReady()
	{
		int n = 0;
		for ( int k = 0; k < nFiles; k++ )
			if ( state.get( k ) == READY )
				n++;
		return n;
	}

	public boolean isComplete()
	{
		for ( int k = 0; k < nFiles; k++ )
			if ( state.get( k ) == WAITING )
				return false;
		return true;
	}

	/** Makes file k visible. Normally called by the watcher, can be called
	 * directly if the acquisition software signals completion itself. **/
	@SuppressWarnings( "unchecked" )
	public void markReady( final int k )
	{
		if ( !state.compareAndSet( k, WAITING, READY ) )
			return;
		// drop the placeholder (and anything in the backing cache) for this cell;
		// grid is 1 x 1 x nFiles, so cell index == file index
		vcache.invalidate( ( long ) k );
		imgNonVolatile.getCache().invalidate( ( long ) k );
		for ( final IntConsumer l : fileReadyListeners )
			l.accept( k );
	}

	int fileIndexOfCell( final long cellIndex )
	{
		// cells span full XY, so the z grid position is the file index
		return ( int ) cellIndex;
	}

	int expectedPlanes( final int k )
	{
		return ( int ) Math.min( planesPerFile, nz - ( long ) k * planesPerFile );
	}

	/** watcher step **/
	void poll()
	{
		try
		{
			final long now = System.currentTimeMillis();
			for ( int k = 0; k < nFiles; k++ )
			{
				if ( state.get( k ) != WAITING )
					continue;
				final File f = fileForIndex.apply( k );
				if ( !f.isFile() )
					continue;
				final long size = f.length();
				if ( size == 0 )
					continue;
				if ( size != lastSize[ k ] )
				{
					lastSize[ k ] = size;
					stableSince[ k ] = now;
					continue;
				}
				final boolean nextExists = k + 1 < nFiles && fileForIndex.apply( k + 1 ).isFile();
				if ( !nextExists && now - stableSince[ k ] < stableMillis )
					continue;
				final int check = checkTiffComplete( f, k );
				if ( check == READY )
					markReady( k );
				else if ( check == FAILED )
					state.set( k, FAILED );
			}
			if ( isComplete() )
			{
				final int nFailed = nFiles - numFilesReady();
				if ( nFailed > 0 )
					IJ.log( "LiveTiffStack: acquisition finished, " + nFailed + " file(s) could not be used." );
				for ( final Runnable l : completeListeners )
					l.run();
				watcher.shutdown();
			}
		}
		catch ( final Throwable t )
		{
			// never let an exception kill the scheduled task
			t.printStackTrace();
		}
	}

	/** @return READY if the header lists enough planes of the right size and the file holds their data,
	 * WAITING if it is not there yet, FAILED if the file can never match **/
	int checkTiffComplete( final File f, final int k )
	{
		final FileInfo[] fi;
		try
		{
			fi = new TiffDecoder( f.getParent(), f.getName() ).getTiffInfo();
		}
		catch ( final Exception e )
		{
			return WAITING;
		}
		if ( fi == null || fi.length == 0 )
			return WAITING;

		final FileInfo first = fi[ 0 ];
		if ( first.width != nx || first.height != ny || first.getBytesPerPixel() * 8 != bitDepth )
		{
			IJ.log( "LiveTiffStack: " + f.getName() + " is " + first.width + "x" + first.height + ", "
					+ first.getBytesPerPixel() * 8 + "-bit; expected " + nx + "x" + ny + ", " + bitDepth + "-bit. Skipping it." );
			return FAILED;
		}
		final int nPlanes = fi.length == 1 ? first.nImages : fi.length;
		if ( nPlanes < expectedPlanes( k ) )
			return WAITING;

		// for uncompressed data, check that the pixel data of the last plane is on disk
		final FileInfo last = fi[ fi.length - 1 ];
		if ( last.compression == FileInfo.COMPRESSION_NONE )
		{
			final long planeBytes = nx * ny * last.getBytesPerPixel();
			final long end = fi.length == 1
					? last.getOffset() + last.nImages * planeBytes + ( long ) ( last.nImages - 1 ) * ( long ) last.gapBetweenImages
					: last.getOffset() + planeBytes;
			if ( f.length() < end )
				return WAITING;
		}
		return READY;
	}

	/** loads one cell = one file **/
	@SuppressWarnings( "rawtypes" )
	Cell loadCell( final long index, final boolean zerosIfNotReady ) throws Exception
	{
		final long[] min = new long[ 3 ];
		final int[] dims = new int[ 3 ];
		grid.getCellDimensions( index, min, dims );
		final int k = fileIndexOfCell( index );
		final int nPix = dims[ 0 ] * dims[ 1 ];
		final int nPl = dims[ 2 ];

		ImageStack stack = null;
		if ( state.get( k ) == READY )
		{
			// the header said complete; retry a few times in case the writer still holds the file
			for ( int attempt = 0; attempt < 10 && stack == null; attempt++ )
			{
				final ImagePlus imp = new Opener().openTiff( fileForIndex.apply( k ).getParent(), fileForIndex.apply( k ).getName() );
				if ( imp != null && imp.getStackSize() >= nPl )
					stack = imp.getStack();
				else
					Thread.sleep( 200 );
			}
			if ( stack == null )
				IJ.log( "LiveTiffStack: could not read " + fileForIndex.apply( k ).getName() + ", showing zeros." );
		}
		else if ( !zerosIfNotReady )
		{
			// should not happen: the gate keeps not-ready cells away from this cache
			IJ.log( "LiveTiffStack: cell " + k + " requested before its file was ready." );
		}

		switch ( bitDepth )
		{
		case 8:
		{
			final byte[] data = new byte[ nPix * nPl ];
			if ( stack != null )
				for ( int z = 0; z < nPl; z++ )
					System.arraycopy( stack.getPixels( z + 1 ), 0, data, z * nPix, nPix );
			return new Cell<>( dims, min, new VolatileByteArray( data, true ) );
		}
		case 16:
		{
			final short[] data = new short[ nPix * nPl ];
			if ( stack != null )
				for ( int z = 0; z < nPl; z++ )
					System.arraycopy( stack.getPixels( z + 1 ), 0, data, z * nPix, nPix );
			return new Cell<>( dims, min, new VolatileShortArray( data, true ) );
		}
		default:
		{
			final float[] data = new float[ nPix * nPl ];
			if ( stack != null )
				for ( int z = 0; z < nPl; z++ )
					System.arraycopy( stack.getPixels( z + 1 ), 0, data, z * nPix, nPix );
			return new Cell<>( dims, min, new VolatileFloatArray( data, true ) );
		}
		}
	}

	/** SpimData with one setup and one timepoint, to be added with BigVolumeBrowser.addSpimData **/
	public AbstractSpimData< ? > getSpimData( final String name )
	{
		final FinalDimensions size = new FinalDimensions( nx, ny, nz );
		final FinalVoxelDimensions voxelDims = new FinalVoxelDimensions( voxelUnit, voxelSize );
		final HashMap< Integer, BasicViewSetup > setups = new HashMap<>( 1 );
		final BasicViewSetup setup = new BasicViewSetup( 0, name, size, voxelDims );
		setup.setAttribute( new Channel( 1 ) );
		setups.put( 0, setup );

		final ArrayList< TimePoint > timepoints = new ArrayList<>( 1 );
		timepoints.add( new TimePoint( 0 ) );

		final SequenceDescriptionMinimal seq = new SequenceDescriptionMinimal( new TimePoints( timepoints ), setups, this, null );

		final AffineTransform3D transform = new AffineTransform3D();
		transform.scale( voxelSize[ 0 ], voxelSize[ 1 ], voxelSize[ 2 ] );
		final ArrayList< ViewRegistration > registrations = new ArrayList<>();
		registrations.add( new ViewRegistration( 0, 0, transform ) );

		final File dummy = null;
		return new AbstractSpimData<>( dummy, seq, new ViewRegistrations( registrations ) );
	}

	@SuppressWarnings( "rawtypes" )
	class SetupLoader extends AbstractViewerSetupImgLoader
	{
		@SuppressWarnings( "unchecked" )
		SetupLoader( final NativeType t, final Volatile v )
		{
			super( t, v );
		}

		@Override
		public RandomAccessibleInterval getVolatileImage( final int timepointId, final int level, final ImgLoaderHint... hints )
		{
			return vimg;
		}

		@Override
		public RandomAccessibleInterval getImage( final int timepointId, final int level, final ImgLoaderHint... hints )
		{
			return imgNonVolatile;
		}

		@Override
		public double[][] getMipmapResolutions()
		{
			return new double[][] { { 1, 1, 1 } };
		}

		@Override
		public AffineTransform3D[] getMipmapTransforms()
		{
			return new AffineTransform3D[] { new AffineTransform3D() };
		}

		@Override
		public int numMipmapLevels()
		{
			return 1;
		}
	}

	@Override
	public SetupLoader getSetupImgLoader( final int setupId )
	{
		return setupLoader;
	}

	@Override
	public CacheControl getCacheControl()
	{
		return queue;
	}
}
