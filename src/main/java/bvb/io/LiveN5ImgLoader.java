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
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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

import org.janelia.saalfeldlab.n5.DataBlock;
import org.janelia.saalfeldlab.n5.DataType;
import org.janelia.saalfeldlab.n5.DatasetAttributes;
import org.janelia.saalfeldlab.n5.N5Reader;

import bdv.AbstractViewerSetupImgLoader;
import bdv.ViewerImgLoader;
import bdv.cache.CacheControl;
import bdv.cache.SharedQueue;
import bdv.img.cache.CreateInvalidVolatileCell;
import bdv.img.cache.VolatileCachedCellImg;
import bdv.spimdata.SequenceDescriptionMinimal;
import bdv.util.MipmapTransforms;
import bdv.util.volatiles.VolatileTypeMatcher;
import bdv.viewer.Source;
import bdv.viewer.render.MipmapOrdering;
import bvb.utils.Misc;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.sequence.BasicViewSetup;
import mpicbg.spim.data.generic.sequence.ImgLoaderHint;
import mpicbg.spim.data.registration.ViewRegistration;
import mpicbg.spim.data.registration.ViewRegistrations;
import mpicbg.spim.data.sequence.TimePoint;
import mpicbg.spim.data.sequence.TimePoints;

/**
 * Image loader for an N5 / Zarr / OME-NGFF multiscale dataset that is still being written.
 * Blocks (chunks) that are not on disk yet are shown as "not loaded" and appear
 * once they are written, at every resolution level.
 * <p>
 * How it works (see also {@link LiveTiffStack}):
 * <ul>
 * <li>one cache cell = one N5 block, sliced at the channel / timepoint of the setup;</li>
 * <li>the cell loader reads the block with {@link N5Reader#readBlock}; if the block is absent
 * or cannot be read (still being written), it marks the cell MISSING and returns {@code null}.
 * A {@code null} value makes both caches forget the entry instead of keeping it VALID,
 * so BVV never receives a COMPLETE tile with zeros;</li>
 * <li>requests for MISSING cells are answered with {@link LoadingStrategy#DONTLOAD}: the volatile
 * cache gives its invalid placeholder and nothing is queued;</li>
 * <li>a poller retries only the MISSING blocks, every {@code pollMillis}. A block it can read is kept
 * (soft reference) for the loader, the cell is invalidated, and the next request loads it;</li>
 * <li>{@link #finish()} (or the idle timeout) ends live mode: blocks still missing are then
 * treated as empty (fill value 0), as for a normal finished dataset where empty chunks were not written.</li>
 * </ul>
 * Spatial transforms, voxel sizes and names are taken from the sources built by N5Viewer,
 * so they match the normal (non-live) N5 opening in BVB.
 */
public class LiveN5ImgLoader implements ViewerImgLoader, AutoCloseable
{
	static final int MISSING = 1;

	private static final CacheHints DONTLOAD = new CacheHints( LoadingStrategy.DONTLOAD, 0, false );

	final N5Reader n5;

	/** dataset paths, finest level first **/
	final String[] levelPaths;

	final DatasetAttributes[] levelAttributes;

	/** index of x, y, c, z, t in the N5 dataset dimensions (-1 if absent) **/
	final int ix, iy, ic, iz, it;

	final int numChannels, numTimepoints, numLevels;

	/** source data type and the type shown in BVB **/
	final DataType dataType;

	@SuppressWarnings( "rawtypes" )
	final NativeType type;

	@SuppressWarnings( "rawtypes" )
	final Volatile vtype;

	final ElementCopy elementCopy;

	final boolean nativeCopy;

	final SharedQueue queue;

	final List< SetupLoader > setupLoaders = new ArrayList<>();

	/** all live images created so far (one per setup, timepoint, level) **/
	final Set< LiveBlockImage > liveImages = ConcurrentHashMap.newKeySet();

	final ScheduledExecutorService poller;

	final ExecutorService checker;

	final AtomicBoolean started = new AtomicBoolean( false );

	final AtomicBoolean finished = new AtomicBoolean( false );

	volatile long lastArrivalMillis;

	/** finish live mode after this many ms without new blocks (0 = never) **/
	volatile long idleFinishMillis = 0;

	final List< Runnable > arrivalListeners = new CopyOnWriteArrayList<>();

	final List< Runnable > finishListeners = new CopyOnWriteArrayList<>();

	/**
	 * @param n5
	 *            reader
	 * @param levelPaths
	 *            dataset paths of the resolution levels, in the same (finest first) order
	 *            as the levels of {@code sources}
	 * @param axisLabels
	 *            labels of the dataset axes in N5 dimension order (x, y, z, c, t; others are ignored)
	 * @param sources
	 *            one source per channel, as N5Viewer builds them; only used for transforms, names and voxel size
	 */
	@SuppressWarnings( { "rawtypes", "unchecked" } )
	public LiveN5ImgLoader( final N5Reader n5, final String[] levelPaths, final String[] axisLabels, final List< Source< ? > > sources )
	{
		this.n5 = n5;
		this.levelPaths = levelPaths;
		numLevels = levelPaths.length;
		levelAttributes = new DatasetAttributes[ numLevels ];
		for ( int s = 0; s < numLevels; s++ )
			levelAttributes[ s ] = n5.getDatasetAttributes( levelPaths[ s ] );

		ix = indexOf( axisLabels, "x" );
		iy = indexOf( axisLabels, "y" );
		ic = indexOf( axisLabels, "c" );
		iz = indexOf( axisLabels, "z" );
		it = indexOf( axisLabels, "t" );
		if ( ix < 0 || iy < 0 )
			throw new IllegalArgumentException( "Dataset has no x and y axes: " + String.join( ",", axisLabels ) );

		final long[] dims0 = levelAttributes[ 0 ].getDimensions();
		numChannels = ic < 0 ? 1 : ( int ) dims0[ ic ];
		numTimepoints = it < 0 ? 1 : ( int ) dims0[ it ];
		if ( sources.size() != numChannels )
			throw new IllegalArgumentException( "Got " + sources.size() + " sources for " + numChannels + " channels." );

		dataType = levelAttributes[ 0 ].getDataType();
		switch ( dataType )
		{
		case UINT8:
			type = new UnsignedByteType();
			nativeCopy = true;
			break;
		case UINT16:
			type = new UnsignedShortType();
			nativeCopy = true;
			break;
		case FLOAT32:
			type = new FloatType();
			nativeCopy = true;
			break;
		case FLOAT64:
			type = new FloatType();
			nativeCopy = false;
			break;
		default:
			// other integer types are clamped to 0..65535, as BVB does for normal N5 sources
			type = new UnsignedShortType();
			nativeCopy = false;
		}
		vtype = ( Volatile ) VolatileTypeMatcher.getVolatileTypeForType( type );
		elementCopy = ElementCopy.get( dataType );

		final int numThreads = Math.max( 2, Runtime.getRuntime().availableProcessors() / 2 );
		// priority 0 (highest) for the coarsest level
		queue = new SharedQueue( numThreads, numLevels );

		for ( int c = 0; c < numChannels; c++ )
			setupLoaders.add( new SetupLoader( c, sources.get( c ), type, vtype ) );

		poller = Executors.newSingleThreadScheduledExecutor( r -> daemon( r, "BVB-live-n5-poller" ) );
		checker = Executors.newFixedThreadPool( 4, r -> daemon( r, "BVB-live-n5-check" ) );
		lastArrivalMillis = System.currentTimeMillis();
	}

	static Thread daemon( final Runnable r, final String name )
	{
		final Thread t = new Thread( r, name );
		t.setDaemon( true );
		return t;
	}

	static int indexOf( final String[] labels, final String label )
	{
		for ( int i = 0; i < labels.length; i++ )
			if ( labels[ i ].equalsIgnoreCase( label ) )
				return i;
		return -1;
	}

	/** starts retrying missing blocks every pollMillis **/
	public LiveN5ImgLoader start( final long pollMillis )
	{
		if ( started.compareAndSet( false, true ) )
			poller.scheduleWithFixedDelay( this::poll, pollMillis, pollMillis, TimeUnit.MILLISECONDS );
		return this;
	}

	/** finish live mode after this many ms without new blocks (0 = never) **/
	public void setIdleFinishMillis( final long ms )
	{
		idleFinishMillis = ms;
	}

	/** called (on the poller thread) when new blocks were found **/
	public void addArrivalListener( final Runnable l )
	{
		arrivalListeners.add( l );
	}

	/** called once when live mode ends **/
	public void addFinishListener( final Runnable l )
	{
		finishListeners.add( l );
	}

	public boolean isFinished()
	{
		return finished.get();
	}

	/** number of requested blocks that are not on disk yet **/
	public int numMissing()
	{
		int n = 0;
		for ( final LiveBlockImage img : liveImages )
			n += img.missing.size();
		return n;
	}

	/** Ends live mode: blocks still missing are shown as empty (0) from now on. **/
	public void finish()
	{
		if ( !finished.compareAndSet( false, true ) )
			return;
		poller.shutdown();
		for ( final LiveBlockImage img : liveImages )
			img.finish();
		for ( final Runnable l : finishListeners )
			l.run();
		for ( final Runnable l : arrivalListeners )
			l.run();
	}

	@Override
	public void close()
	{
		poller.shutdownNow();
		checker.shutdownNow();
	}

	void poll()
	{
		try
		{
			final List< Callable< Integer > > tasks = new ArrayList<>();
			for ( final LiveBlockImage img : liveImages )
				for ( final Long key : img.missing )
					tasks.add( () -> img.retry( key ) ? 1 : 0 );
			int arrived = 0;
			for ( final java.util.concurrent.Future< Integer > f : checker.invokeAll( tasks ) )
				arrived += f.get();
			final long now = System.currentTimeMillis();
			if ( arrived > 0 )
			{
				lastArrivalMillis = now;
				for ( final Runnable l : arrivalListeners )
					l.run();
			}
			else if ( idleFinishMillis > 0 && now - lastArrivalMillis > idleFinishMillis )
				finish();
		}
		catch ( final InterruptedException e )
		{
			Thread.currentThread().interrupt();
		}
		catch ( final Throwable t )
		{
			// never let an exception kill the scheduled task
			t.printStackTrace();
		}
	}

	/** reads a block, null if absent or unreadable (e.g. half written) **/
	DataBlock< ? > tryRead( final int level, final long[] gridPosition )
	{
		try
		{
			return n5.readBlock( levelPaths[ level ], levelAttributes[ level ], gridPosition );
		}
		catch ( final Exception e )
		{
			return null;
		}
	}

	/**
	 * One 3D image (setup, timepoint, level), cells = N5 blocks.
	 */
	@SuppressWarnings( { "rawtypes", "unchecked" } )
	class LiveBlockImage
	{
		final int channel, timepoint, level;

		final DatasetAttributes attr;

		final CellGrid grid;

		final ConcurrentHashMap< Long, Integer > state = new ConcurrentHashMap<>();

		final Set< Long > missing = ConcurrentHashMap.newKeySet();

		final ConcurrentHashMap< Long, SoftReference< DataBlock< ? > > > staged = new ConcurrentHashMap<>();

		final VolatileCache vcache;

		final VolatileCachedCellImg vimg;

		LiveBlockImage( final int channel, final int timepoint, final int level )
		{
			this.channel = channel;
			this.timepoint = timepoint;
			this.level = level;
			attr = levelAttributes[ level ];
			grid = makeGrid( attr );

			final VolatileArrayDataAccess accessType = ( VolatileArrayDataAccess ) ArrayDataAccessFactory.get( type, AccessFlags.setOf( VOLATILE ) );
			final CacheLoader< Long, Cell > loader = this::load;
			final CachedCellImg img = new CachedCellImg( grid, type, new SoftRefLoaderCache< Long, Cell >().withLoader( loader ), accessType );

			final CreateInvalid createInvalid = CreateInvalidVolatileCell.get( grid, ( NativeType ) vtype, false );
			vcache = new WeakRefVolatileCache<>( img.getCache(), queue, createInvalid );
			final VolatileCachedCellImg.Get< Cell > gated = ( index, hints ) ->
				( Cell ) vcache.unchecked().get( index, state.get( index ) == null ? hints : DONTLOAD );
			final CacheHints hints = new CacheHints( LoadingStrategy.VOLATILE, numLevels - 1 - level, false );
			vimg = new LiveVolatileCachedCellImg( grid, ( NativeType ) vtype, hints, gated );
		}

		Cell load( final Long index )
		{
			final long[] gp = n5GridPosition( grid, index, channel, timepoint, attr );
			DataBlock< ? > block = null;
			final SoftReference< DataBlock< ? > > ref = staged.remove( index );
			if ( ref != null )
				block = ref.get();
			if ( block == null )
				block = tryRead( level, gp );
			if ( block == null )
			{
				if ( finished.get() )
					return makeCell( grid, index, null, channel, timepoint, attr );
				// not there yet: remember, and return null so that no cache keeps this entry
				state.put( index, MISSING );
				missing.add( index );
				return null;
			}
			return makeCell( grid, index, block, channel, timepoint, attr );
		}

		/** @return true if the block is now on disk **/
		boolean retry( final Long index )
		{
			if ( finished.get() || !missing.contains( index ) )
				return false;
			final DataBlock< ? > block = tryRead( level, n5GridPosition( grid, index, channel, timepoint, attr ) );
			if ( block == null )
				return false;
			staged.put( index, new SoftReference<>( block ) );
			missing.remove( index );
			// drop the placeholder; the next request loads the block
			vcache.invalidate( index );
			state.remove( index );
			return true;
		}

		void finish()
		{
			for ( final Long index : missing )
			{
				missing.remove( index );
				vcache.invalidate( index );
				state.remove( index );
			}
		}
	}

	/** non-volatile image (for anything other than rendering): absent blocks are zeros, not gated **/
	@SuppressWarnings( { "rawtypes", "unchecked" } )
	CachedCellImg makeNonVolatileImage( final int channel, final int timepoint, final int level )
	{
		final DatasetAttributes attr = levelAttributes[ level ];
		final CellGrid grid = makeGrid( attr );
		final VolatileArrayDataAccess accessType = ( VolatileArrayDataAccess ) ArrayDataAccessFactory.get( type, AccessFlags.setOf( VOLATILE ) );
		final CacheLoader< Long, Cell > loader = index -> makeCell( grid, index,
				tryRead( level, n5GridPosition( grid, index, channel, timepoint, attr ) ), channel, timepoint, attr );
		return new CachedCellImg( grid, type, new SoftRefLoaderCache< Long, Cell >().withLoader( loader ), accessType );
	}

	CellGrid makeGrid( final DatasetAttributes attr )
	{
		final long[] d = attr.getDimensions();
		final int[] b = attr.getBlockSize();
		return new CellGrid(
				new long[] { d[ ix ], d[ iy ], iz < 0 ? 1 : d[ iz ] },
				new int[] { b[ ix ], b[ iy ], iz < 0 ? 1 : b[ iz ] } );
	}

	long[] n5GridPosition( final CellGrid grid, final long index, final int channel, final int timepoint, final DatasetAttributes attr )
	{
		final long[] pos3 = new long[ 3 ];
		grid.getCellGridPositionFlat( index, pos3 );
		final int[] b = attr.getBlockSize();
		final long[] gp = new long[ b.length ];
		gp[ ix ] = pos3[ 0 ];
		gp[ iy ] = pos3[ 1 ];
		if ( iz >= 0 )
			gp[ iz ] = pos3[ 2 ];
		if ( ic >= 0 )
			gp[ ic ] = channel / b[ ic ];
		if ( it >= 0 )
			gp[ it ] = timepoint / b[ it ];
		return gp;
	}

	/** copies the (channel, timepoint) 3D slice of an N-D block into a new cell; block == null gives zeros **/
	@SuppressWarnings( "rawtypes" )
	Cell makeCell( final CellGrid grid, final long index, final DataBlock< ? > block, final int channel, final int timepoint, final DatasetAttributes attr )
	{
		final long[] min = new long[ 3 ];
		final int[] cd = new int[ 3 ];
		grid.getCellDimensions( index, min, cd );
		final int n = cd[ 0 ] * cd[ 1 ] * cd[ 2 ];

		final Object dst;
		final VolatileArrayDataAccess< ? > access;
		if ( type instanceof UnsignedByteType )
		{
			final byte[] a = new byte[ n ];
			dst = a;
			access = new VolatileByteArray( a, true );
		}
		else if ( type instanceof FloatType )
		{
			final float[] a = new float[ n ];
			dst = a;
			access = new VolatileFloatArray( a, true );
		}
		else
		{
			final short[] a = new short[ n ];
			dst = a;
			access = new VolatileShortArray( a, true );
		}

		if ( block != null )
		{
			final int[] bs = block.getSize();
			final int nd = bs.length;
			final int[] stride = new int[ nd ];
			stride[ 0 ] = 1;
			for ( int d = 1; d < nd; d++ )
				stride[ d ] = stride[ d - 1 ] * bs[ d - 1 ];
			final int[] blockSize = attr.getBlockSize();
			int base = 0;
			if ( ic >= 0 )
				base += ( channel % blockSize[ ic ] ) * stride[ ic ];
			if ( it >= 0 )
				base += ( timepoint % blockSize[ it ] ) * stride[ it ];
			final int nx = Math.min( cd[ 0 ], bs[ ix ] );
			final int ny = Math.min( cd[ 1 ], bs[ iy ] );
			final int nz = iz < 0 ? 1 : Math.min( cd[ 2 ], bs[ iz ] );
			final int sx = stride[ ix ], sy = stride[ iy ], sz = iz < 0 ? 0 : stride[ iz ];
			final Object src = block.getData();
			final boolean fastRows = nativeCopy && sx == 1;
			for ( int z = 0; z < nz; z++ )
				for ( int y = 0; y < ny; y++ )
				{
					final int si = base + z * sz + y * sy;
					final int di = ( z * cd[ 1 ] + y ) * cd[ 0 ];
					if ( fastRows )
						System.arraycopy( src, si, dst, di, nx );
					else
						for ( int x = 0; x < nx; x++ )
							elementCopy.copy( src, si + x * sx, dst, di + x );
				}
		}
		return new Cell<>( cd, min, access );
	}

	/** copies one element from an N5 block array into a cell array of the displayed type **/
	interface ElementCopy
	{
		void copy( Object src, int si, Object dst, int di );

		static short clamp16( final long v )
		{
			return ( short ) ( v < 0 ? 0 : v > 65535 ? 65535 : v );
		}

		static ElementCopy get( final DataType t )
		{
			switch ( t )
			{
			case UINT8:
				return ( s, si, d, di ) -> ( ( byte[] ) d )[ di ] = ( ( byte[] ) s )[ si ];
			case UINT16:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = ( ( short[] ) s )[ si ];
			case FLOAT32:
				return ( s, si, d, di ) -> ( ( float[] ) d )[ di ] = ( ( float[] ) s )[ si ];
			case FLOAT64:
				return ( s, si, d, di ) -> ( ( float[] ) d )[ di ] = ( float ) ( ( double[] ) s )[ si ];
			case INT8:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = clamp16( ( ( byte[] ) s )[ si ] );
			case INT16:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = clamp16( ( ( short[] ) s )[ si ] );
			case UINT32:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = clamp16( ( ( int[] ) s )[ si ] & 0xffffffffL );
			case INT32:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = clamp16( ( ( int[] ) s )[ si ] );
			case UINT64:
				return ( s, si, d, di ) -> {
					final long v = ( ( long[] ) s )[ si ];
					( ( short[] ) d )[ di ] = v < 0 ? ( short ) 65535 : clamp16( v );
				};
			case INT64:
				return ( s, si, d, di ) -> ( ( short[] ) d )[ di ] = clamp16( ( ( long[] ) s )[ si ] );
			default:
				throw new IllegalArgumentException( "Data type " + t + " is not supported in live mode." );
			}
		}
	}

	/** SpimData: one setup per channel, all timepoints **/
	public AbstractSpimData< ? > getSpimData( final List< String > names )
	{
		final HashMap< Integer, BasicViewSetup > setups = new HashMap<>( numChannels );
		final FinalDimensions size = new FinalDimensions( makeGrid( levelAttributes[ 0 ] ).getImgDimensions() );
		for ( int c = 0; c < numChannels; c++ )
		{
			final String name = names != null && names.size() == numChannels ? names.get( c ) : setupLoaders.get( c ).src.getName();
			setups.put( c, new BasicViewSetup( c, name, size, setupLoaders.get( c ).src.getVoxelDimensions() ) );
		}
		final ArrayList< TimePoint > timepoints = new ArrayList<>( numTimepoints );
		for ( int t = 0; t < numTimepoints; ++t )
			timepoints.add( new TimePoint( t ) );
		final SequenceDescriptionMinimal seq = new SequenceDescriptionMinimal( new TimePoints( timepoints ), setups, this, null );
		final ArrayList< ViewRegistration > registrations = new ArrayList<>();
		for ( int c = 0; c < numChannels; c++ )
			for ( int t = 0; t < numTimepoints; ++t )
				registrations.add( new ViewRegistration( t, c, new AffineTransform3D() ) );
		final File dummy = null;
		return new AbstractSpimData<>( dummy, seq, new ViewRegistrations( registrations ) );
	}

	/**
	 * Setup loader. Also a {@link MipmapOrdering}, so that BigDataViewer uses the same level order
	 * as BVV ({@link LiveVolatileCachedCellImg#liveLevelOrder}): best level, coarser ones, then finer
	 * ones where nothing coarser is written yet. Finer levels are rendered but not prefetched
	 * (they hold up to 8x more data per level).
	 */
	@SuppressWarnings( "rawtypes" )
	public class SetupLoader extends AbstractViewerSetupImgLoader implements MipmapOrdering
	{
		final int channel;

		final Source< ? > src;

		final AffineTransform3D[] mipmapTransforms;

		final double[][] mipmapResolutions;

		final ConcurrentHashMap< Long, LiveBlockImage > volatileImages = new ConcurrentHashMap<>();

		final ConcurrentHashMap< Long, CachedCellImg > images = new ConcurrentHashMap<>();

		@SuppressWarnings( "unchecked" )
		SetupLoader( final int channel, final Source< ? > src, final NativeType t, final Volatile v )
		{
			super( t, v );
			this.channel = channel;
			this.src = src;
			// same as SourcesImgLoaderBvv: full source transform per level, resolutions relative to level 0
			mipmapTransforms = new AffineTransform3D[ numLevels ];
			mipmapResolutions = new double[ numLevels ][];
			final AffineTransform3D t0 = new AffineTransform3D();
			src.getSourceTransform( 0, 0, t0 );
			final double[] scale0 = Misc.getScale( t0 );
			for ( int s = 0; s < numLevels; s++ )
			{
				final AffineTransform3D ts = new AffineTransform3D();
				src.getSourceTransform( 0, s, ts );
				mipmapTransforms[ s ] = ts;
				final double[] scale = Misc.getScale( ts );
				mipmapResolutions[ s ] = new double[] { scale[ 0 ] / scale0[ 0 ], scale[ 1 ] / scale0[ 1 ], scale[ 2 ] / scale0[ 2 ] };
			}
		}

		@Override
		public MipmapHints getMipmapHints( final AffineTransform3D screenTransform, final int timepoint, final int previousTimepoint )
		{
			final int bestLevel = MipmapTransforms.getBestMipMapLevel( screenTransform, src, timepoint );
			final int maxLevel = numLevels - 1;
			final ArrayList< Level > levels = new ArrayList<>();
			if ( timepoint != previousTimepoint )
			{
				// as DefaultMipmapOrdering: when moving in time, first two passes only (best and coarsest)
				levels.add( level( bestLevel, 0, 1, bestLevel ) );
				if ( maxLevel != bestLevel )
					levels.add( level( maxLevel, 1, 0, bestLevel ) );
				return new MipmapHints( levels, true );
			}
			final int[] order = LiveVolatileCachedCellImg.liveLevelOrder( bestLevel, numLevels );
			for ( int i = 0; i < order.length; ++i )
				levels.add( level( order[ i ], i, -i, bestLevel ) );
			return new MipmapHints( levels, false );
		}

		/** finer than best: rendered if loaded, never prefetched */
		private Level level( final int mipmapLevel, final int renderOrder, final int prefetchOrder, final int bestLevel )
		{
			final CacheHints prefetch = mipmapLevel < bestLevel ? new CacheHints( LoadingStrategy.DONTLOAD, 0, false ) : null;
			return new Level( mipmapLevel, renderOrder, prefetchOrder, null, prefetch );
		}

		private long key( final int timepoint, final int level )
		{
			return ( long ) timepoint * numLevels + level;
		}

		@Override
		public RandomAccessibleInterval getVolatileImage( final int timepointId, final int level, final ImgLoaderHint... hints )
		{
			return volatileImages.computeIfAbsent( key( timepointId, level ), k -> {
				final LiveBlockImage img = new LiveBlockImage( channel, timepointId, level );
				liveImages.add( img );
				return img;
			} ).vimg;
		}

		@Override
		public RandomAccessibleInterval getImage( final int timepointId, final int level, final ImgLoaderHint... hints )
		{
			return images.computeIfAbsent( key( timepointId, level ), k -> makeNonVolatileImage( channel, timepointId, level ) );
		}

		@Override
		public double[][] getMipmapResolutions()
		{
			return mipmapResolutions;
		}

		@Override
		public AffineTransform3D[] getMipmapTransforms()
		{
			return mipmapTransforms;
		}

		@Override
		public int numMipmapLevels()
		{
			return numLevels;
		}
	}

	@Override
	public SetupLoader getSetupImgLoader( final int setupId )
	{
		return setupLoaders.get( setupId );
	}

	@Override
	public CacheControl getCacheControl()
	{
		return queue;
	}
}
