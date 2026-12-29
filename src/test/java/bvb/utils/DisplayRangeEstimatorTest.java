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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.junit.Test;

import net.imglib2.img.array.ArrayImg;
import net.imglib2.img.array.ArrayImgs;
import net.imglib2.img.basictypeaccess.array.FloatArray;
import net.imglib2.type.numeric.real.FloatType;
import net.imglib2.util.ConstantUtils;
import net.imglib2.view.Views;

import bvb.utils.DisplayRangeEstimator.Range;

public class DisplayRangeEstimatorTest
{
	static ArrayImg< FloatType, FloatArray > image(final float... values)
	{
		return ArrayImgs.floats( values, 10, 10, values.length / 100 );
	}
	
	/** values between min and max, all equally likely **/
	static float[] noise(final int n, final double min, final double max)
	{
		final Random rnd = new Random( 5 );
		final float[] out = new float[n];
		for(int i = 0; i < n; i++)
			out[i] = ( float ) ( min + ( max - min ) * rnd.nextDouble() );
		return out;
	}
	
	@Test
	public void testRanges()
	{
		for(final double[] r : new double[][] { {0, 1}, {-3, 2}, {1e-6, 2e-6}, {100, 1e7} })
		{
			final double size = r[1] - r[0];
			final Range range = DisplayRangeEstimator.estimate( image( noise( 100000, r[0], r[1] ) ) );
			assertEquals( r[0], range.min, 0.01 * size );
			assertEquals( r[1], range.max, 0.01 * size );
			assertTrue( range.dataMin <= range.min && range.max <= range.dataMax );
		}
	}
	
	@Test
	public void testOutliersAndNotNumbers()
	{
		final float[] v = noise( 100000, 0, 1 );
		v[10] = 1e6f;
		v[11] = Float.NaN;
		v[12] = Float.POSITIVE_INFINITY;
		v[13] = Float.NEGATIVE_INFINITY;
		final Range range = DisplayRangeEstimator.estimate( image( v ) );
		assertEquals( 1.0, range.max, 0.01 );
		assertEquals( 1e6, range.dataMax, 0 );
	}
	
	@Test
	public void testFewBrightPixels()
	{
		final float[] v = new float[100000];
		v[500] = 7;
		final Range range = DisplayRangeEstimator.estimate( image( v ) );
		assertEquals( 0, range.min, 0 );
		assertEquals( 7, range.max, 0 );
	}
	
	@Test
	public void testNothingToLearn()
	{
		assertNull( DisplayRangeEstimator.estimate( image( new float[1000] ) ) );
		final float[] v = new float[1000];
		java.util.Arrays.fill( v, Float.NaN );
		assertNull( DisplayRangeEstimator.estimate( image( v ) ) );
	}
	
	/** only a part of one slice is read, another one if it is empty **/
	@Test
	public void testLargeImage()
	{
		final long nSize = 1_000_000;
		final long[] nRead = new long[1];
		final Range range = DisplayRangeEstimator.estimate( Views.interval( new net.imglib2.position.FunctionRandomAccessible<>( 3, ( pos, out ) -> 
		{
			nRead[0]++;
			final boolean bInside = pos.getLongPosition( 2 ) < nSize / 3;
			out.set( bInside ? pos.getLongPosition( 0 ) % 100 : 0 );
		}, FloatType::new ), new long[3], new long[] {nSize, nSize, nSize} ) );
		assertEquals( 0, range.min, 0 );
		assertEquals( 99, range.max, 0 );
		assertTrue( nRead[0] <= 2 * 1024 * 1024 + 100 );
		assertNull( DisplayRangeEstimator.estimate( ConstantUtils.constantRandomAccessibleInterval( new FloatType( 3 ), new net.imglib2.FinalInterval( nSize, nSize, nSize ) ) ) );
	}
}
