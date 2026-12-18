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

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.NumericType;

import org.janelia.saalfeldlab.n5.N5Reader;
import org.janelia.saalfeldlab.n5.bdv.MultiscaleDatasets;
import org.janelia.saalfeldlab.n5.bdv.N5Viewer;
import org.janelia.saalfeldlab.n5.metadata.N5ViewerMultichannelMetadata;
import org.janelia.saalfeldlab.n5.ui.DataSelection;
import org.janelia.saalfeldlab.n5.universe.metadata.MultiscaleMetadata;
import org.janelia.saalfeldlab.n5.universe.metadata.N5Metadata;
import org.janelia.saalfeldlab.n5.universe.metadata.canonical.CanonicalMultichannelMetadata;
import org.janelia.saalfeldlab.n5.universe.metadata.ome.ngff.OmeNgffMetadata;
import org.janelia.saalfeldlab.n5.universe.metadata.ome.ngff.OmeNgffMultiScaleMetadata;

import bdv.cache.SharedQueue;
import bdv.tools.brightness.ConverterSetup;
import bdv.util.BdvOptions;
import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import bvb.core.BigVolumeBrowser;
import bvvpg.vistools.BvvStackSource;
import mpicbg.spim.data.generic.AbstractSpimData;
import net.imglib2.util.ValuePair;

public class N5ViewerBVB
{

	public static void addN5ViewerSelectionToBVB(final BigVolumeBrowser bvb, final DataSelection dataSelection) throws IOException
	{
		final N5Reader n5 = dataSelection.n5;
		for(final N5Metadata mdata : expandMultichannel( dataSelection.metadata ))
		{
			addN5MetadataToBVB(bvb, n5, mdata);
		}
	}
	
	/** multichannel metadata is opened as one source per channel, like N5 Viewer does **/
	static List<N5Metadata> expandMultichannel(final List<N5Metadata> metadata)
	{
		final List<N5Metadata> selected = new ArrayList<>();
		for (final N5Metadata meta : metadata) {
			if (meta instanceof N5ViewerMultichannelMetadata) {
				final N5ViewerMultichannelMetadata mc = (N5ViewerMultichannelMetadata)meta;
				for (final MultiscaleMetadata<?> m : mc.getChildrenMetadata())
					selected.add(m);
			} else if (meta instanceof CanonicalMultichannelMetadata) {
				final CanonicalMultichannelMetadata mc = (CanonicalMultichannelMetadata)meta;
				for (final N5Metadata m : mc.getChildrenMetadata())
					selected.add(m);
			} else
				selected.add(meta);
		}
		return selected;
	}
	
	/** sources built from N5 metadata, not added to BVB yet **/
	static class N5Sources
	{
		final String name;
		final List<Source<?>> srcs = new ArrayList<>();
		final List<String> srcNames = new ArrayList<>();
		N5Sources(final String name) { this.name = name; }
	}
	
	public static ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addN5MetadataToBVB(final BigVolumeBrowser bvb, final N5Reader n5, final N5Metadata metadata) throws IOException
	{
		final N5Sources built = buildSources( n5, metadata );
		return bvb.addSourcesList( built.srcs, built.name, built.srcNames, bvb.dataTreeModel.getIconZarr() );
	}
	
	/** builds BDV sources for one N5 image (reads metadata only, no pixels), any thread **/
	static <T extends NumericType<T> & NativeType<T>> N5Sources buildSources(final N5Reader n5, final N5Metadata metadata) throws IOException
	{
		final DataSelection selection = new DataSelection(n5, Collections.singletonList(metadata));
		final SharedQueue sharedQueue = new SharedQueue(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
		final List<ConverterSetup> converterSetups = new ArrayList<>();
		final List<SourceAndConverter<T>> sourcesAndConverters = new ArrayList<>();
		
		final BdvOptions opts = BdvOptions.options();
			N5Viewer.buildN5Sources(
					n5,
					selection,
					sharedQueue,
					converterSetups,
					sourcesAndConverters,
					opts);

		String rootPath = metadata.getPath();
		if(!rootPath.equals( "" ))
		{
			rootPath = "(" + rootPath + ")";
		}
		final URI uri = n5.getURI();
		final N5Sources out = new N5Sources( rootPath + getSourceStyleURI(uri) );
		int nCh = 1;
		for(final SourceAndConverter<T> sac : sourcesAndConverters)
		{
			out.srcs.add( sac.getSpimSource() );
			out.srcNames.add( "channel " + Integer.toString( nCh ) );
			nCh++;
		}
		return out;
	}
	
	/**
	 * Opens the selected OME-NGFF multiscale image(s) in live mode: blocks that are not written yet
	 * appear once they are on disk. See {@link LiveN5ImgLoader}.
	 *
	 * @param pollMillis
	 *            how often missing blocks are retried
	 * @param idleFinishMillis
	 *            end live mode after this long without new blocks (0 = never)
	 */
	public static List< LiveN5ImgLoader > addLiveN5ViewerSelectionToBVB( final BigVolumeBrowser bvb, final DataSelection dataSelection,
			final long pollMillis, final long idleFinishMillis ) throws IOException
	{
		final List< LiveN5ImgLoader > out = new ArrayList<>();
		for ( final N5Metadata meta : dataSelection.metadata )
			out.add( addLiveN5MetadataToBVB( bvb, dataSelection.n5, meta, pollMillis, idleFinishMillis ) );
		return out;
	}

	public static < T extends NumericType< T > & NativeType< T > > LiveN5ImgLoader addLiveN5MetadataToBVB( final BigVolumeBrowser bvb,
			final N5Reader n5, final N5Metadata metadata, final long pollMillis, final long idleFinishMillis ) throws IOException
	{
		final OmeNgffMultiScaleMetadata ms;
		final String[] paths;
		final AffineTransform3D[] transforms;
		if ( metadata instanceof OmeNgffMetadata )
		{
			final OmeNgffMetadata ngff = ( OmeNgffMetadata ) metadata;
			ms = ngff.multiscales[ 0 ];
			paths = ngff.getPaths();
			transforms = ngff.spatialTransforms3d();
		}
		else if ( metadata instanceof OmeNgffMultiScaleMetadata )
		{
			ms = ( OmeNgffMultiScaleMetadata ) metadata;
			paths = ms.getPaths();
			transforms = ms.spatialTransforms3d();
		}
		else
			throw new IOException( "Live mode needs an OME-NGFF multiscale image, got " + metadata.getClass().getSimpleName() + " at " + metadata.getPath() );

		// same level order as N5Viewer uses for the sources
		final String[] levelPaths = MultiscaleDatasets.sort( paths, transforms ).getPaths();
		final String[] axisLabels = ms.getChildrenMetadata()[ 0 ].getAxisLabels();

		// sources only for transforms, names and voxel size (no data is read here)
		final SharedQueue sharedQueue = new SharedQueue( 1 );
		final List< ConverterSetup > converterSetups = new ArrayList<>();
		final List< SourceAndConverter< T > > sourcesAndConverters = new ArrayList<>();
		N5Viewer.buildN5Sources( n5, new DataSelection( n5, Collections.singletonList( metadata ) ), sharedQueue,
				converterSetups, sourcesAndConverters, BdvOptions.options() );
		final List< Source< ? > > srcs = new ArrayList<>();
		final List< String > srcNames = new ArrayList<>();
		for ( final SourceAndConverter< T > sac : sourcesAndConverters )
		{
			srcs.add( sac.getSpimSource() );
			srcNames.add( "channel " + srcs.size() );
		}

		final LiveN5ImgLoader loader = new LiveN5ImgLoader( n5, levelPaths, axisLabels, srcs );
		loader.setIdleFinishMillis( idleFinishMillis );

		String rootPath = metadata.getPath();
		if ( !rootPath.equals( "" ) )
			rootPath = "(" + rootPath + ")";
		final String sBaseName = "live " + rootPath + getSourceStyleURI( n5.getURI() );
		bvb.addLiveN5( loader, sBaseName, srcNames, pollMillis );
		return loader;
	}

	public static String getSourceStyleURI(URI uri) {
        
		
		if (uri == null) return null;

		String sFinalPart = "datasetname";
		String sSuffix = "full address prefix";
		
	
		if(	uri.toString() != null)
		{
			sSuffix = uri.toString();
		}	
		
        String path = uri.getPath();
        
        if (path == null || path.isEmpty()) 
        {
        	if(uri.getHost() != null)
        	{
        		sSuffix = uri.getHost();
        	}
        }
        else
        {
        	if (path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
        	if (path.endsWith("\\")) {
                path = path.substring(0, path.length() - 2);
            }
        	
        	int lastForwardSlash = path.lastIndexOf('/');
            int lastBackwardSlash = path.lastIndexOf('\\');
            int lastSlashIndex = Math.max(lastForwardSlash, lastBackwardSlash);
            if (lastSlashIndex >= 0) 
            {
            	sFinalPart = path.substring(lastSlashIndex + 1);
            }
        }
        return sFinalPart + "(" + sSuffix + ")"; 
    }
}
