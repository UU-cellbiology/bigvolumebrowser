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

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.imglib2.util.ValuePair;

import org.scijava.Context;

import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import mpicbg.spim.data.generic.AbstractSpimData;
import bvb.core.BigVolumeBrowser;
import bvvpg.vistools.BvvStackSource;
import ome.zarr.fiji.bdv.BdvOmeroDisplay;
import ome.zarr.fiji.bdv.PyramidalBdv;
import ome.zarr.fiji.read.OmeZarr;
import ome.zarr.imglib2.util.ZarrUtils;
import ome.zarr.imglib2.PyramidContents;
import ome.zarr.imglib2.metadata.Omero;
import ome.zarr.zarrjava.ZarrJavaPyramidBackend;

/**
 * Shows an OME-Zarr resolution pyramid, read by the OME-Zarr Fiji plugin, in a
 * BigVolumeBrowser window.
 */
public class OmeZarrBVB
{
	private OmeZarrBVB()
	{
		// static utility class
	}

	/**
	 * Opens {@code pyramidal} in a new BigVolumeBrowser window and returns the handle to that {@link BigVolumeBrowser}.
	 */
	public static BigVolumeBrowser showInBVB( final PyramidalBdv< ? > pyramidal )
	{
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( pyramidal.getName() );
		showInBVB(bvb, pyramidal);
		return bvb;
	}
	
	public static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > showInBVB(final BigVolumeBrowser bvb, final PyramidalBdv< ? > pyramidal )
	{
		return showInBVB( bvb, pyramidal, null );
	}
	
	/** fallbackName: used when the OME-Zarr has no name in its metadata (for example the folder name), null for "OME-Zarr" **/
	public static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > showInBVB(final BigVolumeBrowser bvb, final PyramidalBdv< ? > pyramidal, final String fallbackName )
	{
		final ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > added = addSources( bvb, pyramidal, fallbackName );
		registerWindow( bvb, pyramidal );
		return added;
	}

	/**
	 * Adds every channel of the {@code pyramidal} as one BVV source, grouped under the
	 * dataset name, and applies the OME-Zarr display settings. Source names are
	 * left to the sources themselves, which already carry the OME-Zarr channel
	 * labels.
	 */
	static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > addSources( final BigVolumeBrowser bvb, final PyramidalBdv< ? > pyramidal, final String fallbackName )
	{
		final List< Source< ? > > spimSources = new ArrayList<>();
		for ( final SourceAndConverter< ? > sourceAndConverters : pyramidal.asSources() )
			spimSources.add( sourceAndConverters.getSpimSource() );
		final ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > added =
				bvb.addSourcesList( spimSources, datasetName( pyramidal, fallbackName ), null, bvb.dataTreeModel.getIconZarr() );
		// null means BVB turned the sources down, e.g. because of their pixel type;
		// it has logged why, but the caller still has to hear that nothing was shown.
		if ( added == null )
			throw new IllegalStateException( "BigVolumeBrowser cannot display this dataset, see the log for the reason." );
		applyChannelProperties( bvb, pyramidal.getPyramidContents(), added.getB() );
		return added;
	}

	/**
	 * Applies the OME-Zarr's OMERO display settings to the BVV sources.
	 * <p>
	 * Color, display range, per-channel visibility and the start timepoint are set
	 * by {@link BdvOmeroDisplay}, the same code the OME-Zarr plugin uses for
	 * BigDataViewer, so a dataset looks the same in both viewers. That works
	 * because {@code BvvHandle} exposes the same BigDataViewer core types a
	 * {@code BdvHandle} does — {@link bdv.viewer.ConverterSetups} and
	 * {@link bdv.viewer.ViewerState} — even though the two handles are otherwise
	 * unrelated.
	 */
	private static void applyChannelProperties( final BigVolumeBrowser bvb, final PyramidContents< ? > contents,
			final List< BvvStackSource< ? > > bvvSources )
	{
		final List< SourceAndConverter< ? > > viewerSources = new ArrayList<>();
		for ( final BvvStackSource< ? > bvvSource : bvvSources )
			viewerSources.addAll( bvvSource.getSources() );
		final List< Omero.Channel > omeroChannels = contents.omeroChannels();
		BdvOmeroDisplay.setTimepoint( contents.omero(), bvb.bvvViewer.state() );
		BdvOmeroDisplay.apply( omeroChannels, viewerSources, bvb.bvvHandle.getConverterSetups(), bvb.bvvViewer.state() );
		setBrightnessSliders( bvb, omeroChannels, bvvSources );
	}

	/**
	 * Moves BVB's brightness sliders onto the already applied display range and
	 * takes their travel from the OMERO window's min and max.
	 * <p>
	 * BVV keeps its own brightness state in {@code MinMaxGroup}s that only
	 * {@link BvvStackSource} writes. Without this the sliders stay at BVB's
	 * defaults. {@code MinMaxGroup.setRange} pulls the range inside the bounds, so
	 * both checks matter: a missing min and max read as 0 and 0, and too-narrow
	 * bounds would undo the range set just before.
	 */
	private static void setBrightnessSliders( final BigVolumeBrowser bvb, final List< Omero.Channel > omeroChannels,
			final List< BvvStackSource< ? > > bvvSources )
	{
		if ( omeroChannels.isEmpty() )
			return;
		for ( int channelNumber = 0; channelNumber < bvvSources.size(); channelNumber++ )
		{
			final Omero.Channel omeroChannel = omeroChannels.get( channelNumber );
			if ( omeroChannel == null || omeroChannel.window() == null )
				continue;
			final Omero.Channel.Window window = omeroChannel.window();
			final BvvStackSource< ? > bvvSource = bvvSources.get( channelNumber );
			bvvSource.setDisplayRange( window.start(), window.end() );
			bvb.keepDisplayRange( bvvSource );
			if ( window.max() > window.min() )
				bvvSource.setDisplayRangeBounds( Math.min( window.min(), window.start() ), Math.max( window.max(), window.end() ) );
		}
	}

	/**
	 * Makes the BVV frame known to the OME-Zarr plugin, which tracks the window
	 * last holding an OME-Zarr for the "open the current OME-Zarr in …" commands.
	 * The frame maps to this OME-Zarr whenever one of its sources is the viewer's
	 * current source.
	 * <p>
	 * {@link BigVolumeBrowser#restartBVV()} builds a new viewer and frame, so the
	 * registration is renewed on {@code bvbRestarted}. It and the old frame's
	 * {@code windowClosed} may arrive in any order, and the reference count stays
	 * balanced either way.
	 */
	static void registerWindow( final BigVolumeBrowser bvb, final PyramidalBdv< ? > pyramidal )
	{
		pyramidal.registerViewer( bvb.bvvViewer );
		bvb.addBVBListener( () -> pyramidal.registerViewer( bvb.bvvViewer ) ); // NB: a restart replaces the viewer, and this call has to register the new one. bvb.bvvViewer needs to be read again.
	}
	
	public static ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > openURIZarrJavaBackend(final BigVolumeBrowser bvb, final URI uri)
	{
		final PyramidalBdv< ? > pyramidal = readZarrJavaBackend( uri );
		return OmeZarrBVB.showInBVB( bvb, pyramidal, nameFromURI( uri ) );	
	}
	
	static String datasetName( final PyramidalBdv< ? > pyramidal, final String fallbackName )
	{
		final String name = pyramidal.getName();
		if ( name != null && !name.trim().isEmpty() )
			return name;
		return fallbackName == null || fallbackName.isEmpty() ? "OME-Zarr" : fallbackName;
	}
	
	/** last part of the path of a URI, for example "brain.zarr" **/
	static String nameFromURI( final URI uri )
	{
		String path = uri.getPath();
		if ( path == null || path.isEmpty() )
			return uri.toString();
		while ( path.endsWith( "/" ) && path.length() > 1 )
			path = path.substring( 0, path.length() - 1 );
		return path.substring( path.lastIndexOf( '/' ) + 1 );
	}
	
	/** 
	 * Reads the OME-Zarr metadata (no pixels) now, on the calling thread, 
	 * and returns the step that adds it to BVB (to run on the Swing thread).
	 * Kept here so that DataOpener does not load OME-Zarr plugin classes when the plugin is missing.
	 */
	static Supplier< ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > > prepareZarrJavaBackend(final BigVolumeBrowser bvb, final URI uri)
	{
		final PyramidalBdv< ? > pyramidal = readZarrJavaBackend( uri );
		return () -> showInBVB( bvb, pyramidal, nameFromURI( uri ) );
	}
	
	static boolean isZarr(final URI uri)
	{
		return ZarrUtils.isZarr( uri );
	}
	
	/** reads the OME-Zarr metadata (no pixels yet), any thread **/
	static PyramidalBdv< ? > readZarrJavaBackend(final URI uri)
	{
		final Context context = new Context();
		final OmeZarr omeZarr = new OmeZarr( uri, context, new ZarrJavaPyramidBackend() );
		return new PyramidalBdv<>( context, omeZarr.readContents() );
	}
}
