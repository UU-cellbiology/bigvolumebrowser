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
package bvb.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import net.imglib2.type.numeric.RealType;
import net.imglib2.type.numeric.integer.UnsignedByteType;
import net.imglib2.type.numeric.integer.UnsignedShortType;

import bdv.tools.brightness.ConverterSetup;
import bvb.gui.data.BVBSpimDataInfo;
import bvb.utils.DisplayRangeEstimator;
import bvb.utils.DisplayRangeEstimator.Range;
import bvvpg.vistools.BvvStackSource;
import ij.IJ;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.sequence.BasicViewSetup;
import mpicbg.spim.data.sequence.Channel;

/**
 * Sets the display range of newly added images from their values, see {@link DisplayRangeEstimator}. 
 * It reads pixels in the background, so the range changes a bit later. 
 * <p>
 * Only for sources nobody has chosen a range for: they still have the full range of the pixel type 
 * (0-255 or 0-65535, also used for float images, and by Bio-Formats as a placeholder).
 */
class AutoDisplayRange
{
	private static final int MAX_THREADS = 4;
	
	/** largest number of tiles that are read to find the range of their channel **/
	private static final int MAX_TILES = 8;
	
	private final BigVolumeBrowser bvb;
	
	/** sources waiting for their range **/
	private final Set< BvvStackSource< ? > > waiting = ConcurrentHashMap.newKeySet();
	
	private final ThreadPoolExecutor executor;
	
	AutoDisplayRange(final BigVolumeBrowser bvb_)
	{
		bvb = bvb_;
		executor = new ThreadPoolExecutor( MAX_THREADS, MAX_THREADS, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> 
		{
			final Thread thread = new Thread( r, "BVB display range" );
			thread.setDaemon( true );
			return thread;
		} );
		executor.allowCoreThreadTimeOut( true );
	}
	
	/** 
	 * Starts looking for the ranges of the sources of an image. 
	 * Marks the info when it is done, so it does not happen again after a restart. 
	 */
	void start(final AbstractSpimData< ? > spimData, final List< BvvStackSource< ? > > sources, final BVBSpimDataInfo info)
	{
		final int nTimePoint = bvb.bvvViewer.state().getCurrentTimepoint();
		final Collection< List< BvvStackSource< ? > > > groups = groupByChannel( spimData, sources );
		if(groups.isEmpty())
		{
			info.bAutoRange = false;
			return;
		}
		final AtomicInteger nLeft = new AtomicInteger( groups.size() );
		for(final List< BvvStackSource< ? > > group : groups)
		{
			waiting.addAll( group );
			executor.execute( () -> 
			{
				final Range range = estimate( group, nTimePoint );
				SwingUtilities.invokeLater( () -> 
				{
					//a restart in the meantime: the new sources have their own search
					if(!bvb.isSourceAdded( group.get( 0 ) ))
						return;
					for(final BvvStackSource< ? > source : group)
						apply( source, range );
					if(nLeft.decrementAndGet() == 0)
						info.bAutoRange = false;
				} );
			} );
		}
	}
	
	/** the source keeps the range it has now, even if it is the full one **/
	void keep(final BvvStackSource< ? > source)
	{
		waiting.remove( source );
	}
	
	/** 
	 * Sources without a chosen range. Those of the same channel (for example, tiles) 
	 * are in one group and get the same range, otherwise the borders between them would be visible. 
	 */
	private static Collection< List< BvvStackSource< ? > > > groupByChannel(final AbstractSpimData< ? > spimData, final List< BvvStackSource< ? > > sources)
	{
		final List< ? extends BasicViewSetup > setups = spimData.getSequenceDescription().getViewSetupsOrdered();
		final Map< Object, List< BvvStackSource< ? > > > groups = new LinkedHashMap<>();
		for(int i = 0; i < sources.size(); i++)
		{
			final BvvStackSource< ? > source = sources.get( i );
			if(!isRangeNeeded( source ))
				continue;
			final Channel channel = i < setups.size() ? setups.get( i ).getAttribute( Channel.class ) : null;
			final Object key = channel == null ? source : Integer.valueOf( channel.getId() );
			groups.computeIfAbsent( key, k -> new ArrayList<>() ).add( source );
		}
		return groups.values();
	}
	
	private static boolean isRangeNeeded(final BvvStackSource< ? > source)
	{
		return source.getSources().get( 0 ).getSpimSource().getType() instanceof RealType && hasFullRange( source );
	}
	
	private static boolean hasFullRange(final BvvStackSource< ? > source)
	{
		final ConverterSetup setup = source.getConverterSetups().get( 0 );
		final double max = setup.getDisplayRangeMax();
		return setup.getDisplayRangeMin() == 0 && (max == 255 || max == 65535);
	}
	
	/** common range of the sources (of some of them, if there are many), null if not found **/
	private Range estimate(final List< BvvStackSource< ? > > group, final int nTimePoint)
	{
		Range out = null;
		final int nRead = Math.min( MAX_TILES, group.size() );
		for(int i = 0; i < nRead; i++)
		{
			final BvvStackSource< ? > source = group.get( ( int ) ( ( long ) i * group.size() / nRead ) );
			try
			{
				final Range range = DisplayRangeEstimator.estimate( bvb.getSpimSource( source ), nTimePoint );
				if(range != null)
					out = range.join( out );
			}
			catch(final RuntimeException e)
			{
				IJ.log( "BVB: could not choose the display range from the data (" + e.toString() + ")." );
			}
		}
		return out;
	}
	
	private void apply(final BvvStackSource< ? > source, final Range range)
	{
		//somebody has set the range in the meantime
		if(!waiting.remove( source ) || !hasFullRange( source ))
			return;
		final Object type = bvb.getSpimSource( source ).getType();
		if(type instanceof UnsignedByteType)
		{
			setBounds( source, 0, 255 );
		}
		else if(type instanceof UnsignedShortType)
		{
			setBounds( source, 0, 65535 );
		}
		else if(range != null)
		{
			setBounds( source, range.dataMin, range.dataMax );
		}
		if(range != null)
		{
			source.setDisplayRange( range.min, range.max );
			source.setAlphaRange( range.min, range.max );
		}
	}
	
	/** ends of the brightness and opacity sliders, a range outside of them would be cut **/
	private static void setBounds(final BvvStackSource< ? > source, final double min, final double max)
	{
		source.setDisplayRangeBounds( min, max );
		source.setAlphaRangeBounds( min, max );
	}
}
