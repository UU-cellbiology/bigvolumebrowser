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
package bvb.utils;

import java.util.Arrays;

import net.imglib2.Cursor;
import net.imglib2.FinalInterval;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.type.numeric.RealType;
import net.imglib2.util.Intervals;
import net.imglib2.view.Views;

import bdv.viewer.Source;

/**
 * Display range that suits the values of an image. The range of the pixel type rarely does: 
 * many 16-bit images use a small part of it, and float values can be anything.
 * <p>
 * Looks at the coarsest resolution level only, and for large images only at a part of one slice, 
 * so for remote data few blocks are loaded.
 */
public class DisplayRangeEstimator
{
	/** images (coarsest level) up to this number of voxels are read completely **/
	static final long MAX_VOXELS_WHOLE = 4_000_000;
	
	/** largest width and height of the part of a slice that is read **/
	static final long MAX_SLICE_SIZE = 1024;
	
	/** number of values used to find the percentiles **/
	static final int MAX_SAMPLES = 1_000_000;
	
	/** part of the darkest and of the brightest values left out of the range **/
	static final double CUT_OFF = 0.001;
	
	/** display range and the range of all values found **/
	public static class Range
	{
		public final double min, max;
		public final double dataMin, dataMax;
		
		Range(final double min, final double max, final double dataMin, final double dataMax)
		{
			this.min = min;
			this.max = max;
			this.dataMin = dataMin;
			this.dataMax = dataMax;
		}
		
		/** range that covers this one and the other (can be null) **/
		public Range join(final Range other)
		{
			if(other == null)
				return this;
			return new Range( Math.min( min, other.min ), Math.max( max, other.max ), 
					Math.min( dataMin, other.dataMin ), Math.max( dataMax, other.dataMax ) );
		}
	}
	
	/** 
	 * Reads pixels (waits for them), so call it from a background thread. 
	 * @return null if the values say nothing about the range (all the same, or not numbers) 
	 */
	public static Range estimate(final Source< ? > source, final int nTimePoint)
	{
		if(!source.isPresent( nTimePoint ))
			return null;
		final RandomAccessibleInterval< ? > rai = source.getSource( nTimePoint, source.getNumMipmapLevels() - 1 );
		if(!(rai.getType() instanceof RealType))
			return null;
		@SuppressWarnings( { "unchecked", "rawtypes" } )
		final RandomAccessibleInterval< ? extends RealType< ? > > img = ( RandomAccessibleInterval ) rai;
		return estimate( img );
	}
	
	/** see {@link #estimate(Source, int)}, for a 3D image **/
	static Range estimate(final RandomAccessibleInterval< ? extends RealType< ? > > img)
	{
		if(Intervals.numElements( img ) <= MAX_VOXELS_WHOLE)
			return fromValues( img );
		//the middle slice, or another one if it is empty
		for(final double dPosition : new double[] {0.5, 0.25, 0.75})
		{
			final Range range = fromValues( Views.interval( img, slicePart( img, dPosition ) ) );
			if(range != null)
				return range;
		}
		return null;
	}
	
	/** central part of the XY slice at the relative Z position (0-1) **/
	private static FinalInterval slicePart(final RandomAccessibleInterval< ? > img, final double dPosition)
	{
		final long[] min = img.minAsLongArray();
		final long[] max = img.maxAsLongArray();
		for(int d = 0; d < 2; d++)
		{
			final long nCut = Math.max( 0, img.dimension( d ) - MAX_SLICE_SIZE );
			min[d] += nCut / 2;
			max[d] -= nCut - nCut / 2;
		}
		min[2] += ( long ) ( dPosition * ( img.dimension( 2 ) - 1 ) );
		max[2] = min[2];
		return new FinalInterval( min, max );
	}
	
	private static Range fromValues(final RandomAccessibleInterval< ? extends RealType< ? > > img)
	{
		//odd, so samples do not always fall on the same columns of an image with an even width
		final long nStep = ( 1 + ( Intervals.numElements( img ) - 1 ) / MAX_SAMPLES ) | 1;
		final double[] samples = new double[ MAX_SAMPLES ];
		int nSamples = 0;
		double dataMin = Double.POSITIVE_INFINITY;
		double dataMax = Double.NEGATIVE_INFINITY;
		long i = 0;
		final Cursor< ? extends RealType< ? > > cursor = Views.flatIterable( img ).cursor();
		while(cursor.hasNext())
		{
			final double v = cursor.next().getRealDouble();
			final boolean bSample = i++ % nStep == 0;
			if(Double.isNaN( v ) || Double.isInfinite( v ))
				continue;
			dataMin = Math.min( dataMin, v );
			dataMax = Math.max( dataMax, v );
			if(bSample)
				samples[nSamples++] = v;
		}
		if(!(dataMax > dataMin))
			return null;
		Arrays.sort( samples, 0, nSamples );
		if(nSamples > 0)
		{
			final int nCut = ( int ) ( CUT_OFF * nSamples );
			final double min = samples[nCut];
			final double max = samples[nSamples - 1 - nCut];
			if(max > min)
				return new Range( min, max, dataMin, dataMax );
		}
		//only a few pixels differ from the rest
		return new Range( dataMin, dataMax, dataMin, dataMax );
	}
}
