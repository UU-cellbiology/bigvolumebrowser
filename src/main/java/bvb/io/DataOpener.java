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

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

import org.janelia.saalfeldlab.n5.N5Reader;
import org.janelia.saalfeldlab.n5.bdv.N5ViewerCreator;
import org.janelia.saalfeldlab.n5.ij.N5Importer;
import org.janelia.saalfeldlab.n5.metadata.N5ViewerMultichannelMetadata;
import org.janelia.saalfeldlab.n5.universe.N5DatasetDiscoverer;
import org.janelia.saalfeldlab.n5.universe.N5TreeNode;
import org.janelia.saalfeldlab.n5.universe.metadata.MultiscaleMetadata;
import org.janelia.saalfeldlab.n5.universe.metadata.N5DatasetMetadata;
import org.janelia.saalfeldlab.n5.universe.metadata.N5Metadata;
import org.janelia.saalfeldlab.n5.universe.metadata.canonical.CanonicalMultichannelMetadata;

import mpicbg.spim.data.generic.AbstractSpimData;
import net.imglib2.util.ValuePair;

import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.data.BVBSpimDataInfo;
import bvb.scijava.OpenInBVBCommand;
import bvvpg.vistools.BvvStackSource;

/**
 * Opens image data from a path or URI without any dialogs, for programs embedding BVB 
 * (see {@link BigVolumeBrowser#openData(String)}).
 */
public class DataOpener
{
	/**
	 * Opens an image and adds it to BVB, returns its SpimData and BVV sources (one per channel).
	 * <ul>
	 * <li> BDV XML/HDF5: {@code .xml} file (or the {@code .h5} next to it); 
	 * <li> OME-Zarr: local folder or http(s)/s3 URI. Read with the OME-Zarr plugin (zarr-java) when it is installed
	 * and the BVB setting does not ask for N5Reader, otherwise with the N5 libraries;
	 * <li> N5 (and Zarr without OME metadata): local folder or URI. If the container has several images, 
	 * give the image path inside it, for example {@code /data/brain.n5/setup0};
	 * <li> anything else: Bio-Formats.
	 * </ul>
	 * Reading metadata (and, for remote data, the network) happens on the calling thread, 
	 * so call it from a background thread; the sources are added on the Swing thread (and this call waits for it).
	 * @throws IOException if the location does not exist or cannot be read, 
	 * IllegalArgumentException if it holds no image or several (with their paths in the message)
	 */
	public static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > open(final BigVolumeBrowser bvb, final String location) throws IOException
	{
		if(location == null || location.trim().isEmpty())
			throw new IllegalArgumentException( "No location given." );
		final String loc = location.trim();
		final boolean bRemote = loc.contains( "://" ) && !loc.toLowerCase( Locale.ROOT ).startsWith( "file:" );
		if(bRemote)
		{
			return openZarrOrN5( bvb, loc, URI.create( loc ) );
		}
		final File f = loc.toLowerCase( Locale.ROOT ).startsWith( "file:" ) ? new File( URI.create( loc ) ) : new File( loc );
		if(!f.exists())
			throw new FileNotFoundException( "BVB: " + f.getPath() + " does not exist." );
		if(f.isDirectory())
		{
			if(!isZarrOrN5Folder( f ))
				throw new IllegalArgumentException( "BVB: " + f.getPath() + " is a folder, but not an OME-Zarr, Zarr or N5 container." );
			return openZarrOrN5( bvb, f.getAbsolutePath(), f.toURI() );
		}
		final String sExt = getExtension( f );
		if(sExt.equals( "xml" ))
			return openBDVorBF( bvb, f.getAbsolutePath(), 0 );
		if(sExt.equals( "h5" ))
		{
			final String sPath = f.getAbsolutePath();
			final File fXML = new File(sPath.substring( 0, sPath.length() - 2 ) + "xml");
			if(fXML.exists())
				return openBDVorBF( bvb, fXML.getAbsolutePath(), 0 );
		}
		return openBDVorBF( bvb, f.getAbsolutePath(), 1 );
	}
	
	static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > openBDVorBF(final BigVolumeBrowser bvb, final String sPath, final int nType) throws IOException
	{
		final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo;
		try
		{
			spimDataInfo = bvb.spimDataWrapper.createSpimDataBDVorBF( sPath, nType );
		}
		catch(final RuntimeException e)
		{
			throw new IOException( "BVB: cannot read " + sPath + ": " + e.getMessage(), e );
		}
		if(spimDataInfo.getA() == null)
			throw new IOException( "BVB: cannot read " + sPath + ", see the log." );
		return checkAdded( sPath, onSwingThread( () -> bvb.addSpimData( spimDataInfo.getA(), spimDataInfo.getB() ) ) );
	}
	
	static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > openZarrOrN5(final BigVolumeBrowser bvb, final String location, final URI uri) throws IOException
	{
		if(useZarrJava( uri ))
		{
			final Supplier< ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > > adder;
			try
			{
				adder = OmeZarrBVB.prepareZarrJavaBackend( bvb, uri );
			}
			catch(final RuntimeException e)
			{
				throw new IOException( "BVB: cannot read OME-Zarr " + uri + ": " + e.getMessage(), e );
			}
			return checkAdded( location, onSwingThread( adder ) );
		}
		return openN5( bvb, location );
	}
	
	/** zarr-java (OME-Zarr plugin) for OME-Zarr when it is installed and the BVB setting allows it **/
	static boolean useZarrJava(final URI uri)
	{
		if(!OpenInBVBCommand.omeZarrInstalled() || BVBSettings.sOMEZarrBackend.equals( "N5Reader" ))
			return false;
		try
		{
			return OmeZarrBVB.isZarr( uri );
		}
		catch(final Exception e)
		{
			return false;
		}
	}
	
	static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > openN5(final BigVolumeBrowser bvb, final String location) throws IOException
	{
		final N5ViewerBVB.N5Sources all = readN5( location );
		return checkAdded( location, onSwingThread( () -> bvb.addSourcesList( all.srcs, all.name, all.srcNames, bvb.dataTreeModel.getIconZarr() ) ) );
	}
	
	/** finds the one image in an N5/Zarr location and builds its sources (one per channel), reads metadata only **/
	static N5ViewerBVB.N5Sources readN5(final String location) throws IOException
	{
		final N5Importer.N5ViewerReaderFun readerFun = new N5Importer.N5ViewerReaderFun();
		final N5Reader n5 = readerFun.apply( location );
		if(n5 == null)
			throw new IOException( "BVB: cannot open " + location + (readerFun.message == null ? "" : ": " + readerFun.message) );
		String sBase = new N5Importer.N5BasePathFun().apply( location );
		if(sBase == null)
			sBase = "";
		
		final ExecutorService exec = Executors.newFixedThreadPool( Math.max( 1, Math.min( 4, Runtime.getRuntime().availableProcessors() ) ) );
		final N5TreeNode root;
		try
		{
			final N5DatasetDiscoverer discoverer = new N5DatasetDiscoverer( n5, exec, 
					Arrays.asList( N5ViewerCreator.n5vParsers ), Arrays.asList( N5ViewerCreator.n5vGroupParsers ) );
			root = discoverer.discoverAndParseRecursive( sBase );
		}
		finally
		{
			exec.shutdown();
		}
		final List< N5Metadata > images = new ArrayList<>();
		findImages( root, images );
		if(images.isEmpty())
			throw new IllegalArgumentException( "BVB: no image found in " + location );
		if(images.size() > 1)
		{
			final StringBuilder sb = new StringBuilder( "BVB: " + location + " holds several images, add the path of one to the location:" );
			for(final N5Metadata m : images)
				sb.append( "\n  " ).append( m.getPath() );
			throw new IllegalArgumentException( sb.toString() );
		}
		final List< N5Metadata > channels = N5ViewerBVB.expandMultichannel( images );
		final List< N5ViewerBVB.N5Sources > built = new ArrayList<>();
		for(final N5Metadata m : channels)
			built.add( N5ViewerBVB.buildSources( n5, m ) );
		//multichannel metadata gives one source per channel, put them in one group
		final N5ViewerBVB.N5Sources all = new N5ViewerBVB.N5Sources( built.get( 0 ).name );
		for(final N5ViewerBVB.N5Sources b : built)
		{
			all.srcs.addAll( b.srcs );
			for(int i = 0; i < b.srcs.size(); i++)
				all.srcNames.add( "channel " + (all.srcNames.size() + 1) );
		}
		return all;
	}
	
	/** top-most nodes with image metadata **/
	static void findImages(final N5TreeNode node, final List< N5Metadata > images)
	{
		final N5Metadata meta = node.getMetadata();
		if(meta instanceof MultiscaleMetadata || meta instanceof N5DatasetMetadata 
				|| meta instanceof N5ViewerMultichannelMetadata || meta instanceof CanonicalMultichannelMetadata)
		{
			images.add( meta );
			return;
		}
		for(final N5TreeNode child : node.childrenList())
			findImages( child, images );
	}
	
	static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > checkAdded(final String location, 
			final ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > added)
	{
		//null means BVB turned the sources down (for example the pixel type), it logged why
		if(added == null)
			throw new IllegalArgumentException( "BVB cannot display " + location + ", see the log for the reason." );
		return added;
	}
	
	static < T > T onSwingThread(final Supplier< T > job) throws IOException
	{
		if(SwingUtilities.isEventDispatchThread())
			return job.get();
		final List< T > out = new ArrayList<>( 1 );
		try
		{
			SwingUtilities.invokeAndWait( () -> out.add( job.get() ) );
		}
		catch ( final InterruptedException e )
		{
			Thread.currentThread().interrupt();
			throw new IOException( "BVB: interrupted while adding data", e );
		}
		catch ( final InvocationTargetException e )
		{
			final Throwable cause = e.getCause();
			if(cause instanceof RuntimeException)
				throw (RuntimeException) cause;
			throw new IOException( "BVB: adding data failed: " + cause, cause );
		}
		return out.get( 0 );
	}
	
	/** a folder BVB opens as OME-Zarr, Zarr or N5 **/
	public static boolean isZarrOrN5Folder(final File dir)
	{
		final String sName = dir.getName().toLowerCase(Locale.ROOT);
		if(sName.endsWith( ".zarr" ) || sName.endsWith( ".n5" ))
			return true;
		final String [] markers = {".zattrs", ".zgroup", ".zarray", "zarr.json", "attributes.json"};
		for(String marker : markers)
		{
			if(new File(dir, marker).exists())
				return true;
		}
		return false;
	}
	
	public static String getExtension(final File f)
	{
		final String sName = f.getName();
		final int i = sName.lastIndexOf( '.' );
		return i > 0 ? sName.substring( i + 1 ).toLowerCase(Locale.ROOT) : "";
	}
}
