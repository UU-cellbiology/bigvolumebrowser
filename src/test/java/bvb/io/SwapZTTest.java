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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.function.IntPredicate;

import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import bvb.core.BVBSettings;
import ij.CompositeImage;
import ij.IJ;
import ij.ImagePlus;
import ij.process.ImageProcessor;
import mpicbg.spim.data.generic.AbstractSpimData;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.type.numeric.RealType;

/** Z-stacks stored as a time series of single planes: opening them with Z and T swapped **/
public class SwapZTTest
{
	@ClassRule
	public static TemporaryFolder tmp = new TemporaryFolder();
	
	static final int W = 20, H = 15;
	
	static int value(final int x, final int y, final int c, final int z, final int t)
	{
		return 1000 * (c + 1) + 100 * z + 10 * t + 3 * x + y;
	}
	
	static ImagePlus image(final int w, final int h, final int nC, final int nZ, final int nT)
	{
		final ImagePlus imp = IJ.createHyperStack( "series", w, h, nC, nZ, nT, 16 );
		for(int t = 0; t < nT; t++)
			for(int z = 0; z < nZ; z++)
				for(int c = 0; c < nC; c++)
				{
					final ImageProcessor ip = imp.getStack().getProcessor( imp.getStackIndex( c + 1, z + 1, t + 1 ) );
					for(int y = 0; y < h; y++)
						for(int x = 0; x < w; x++)
							ip.set( x, y, value( x, y, c, z, t ) );
				}
		return imp;
	}
	
	static String save(final ImagePlus imp, final String sName)
	{
		final File f = new File( tmp.getRoot(), sName );
		assertTrue( IJ.saveAsTiff( imp, f.getPath() ) );
		return f.getPath();
	}
	
	static void checkSizes(final AbstractSpimData< ? > data, final int nC, final int nZ, final int nT)
	{
		assertEquals( nC, data.getSequenceDescription().getViewSetupsOrdered().size() );
		assertEquals( nT, data.getSequenceDescription().getTimePoints().size() );
		assertEquals( nZ, pixels( data, 0, 0 ).dimension( 2 ) );
		assertEquals( nZ, data.getSequenceDescription().getViewSetupsOrdered().get( 0 ).getSize().dimension( 2 ) );
	}
	
	@SuppressWarnings( "unchecked" )
	static RandomAccessibleInterval< ? extends RealType< ? > > pixels(final AbstractSpimData< ? > data, final int nSetup, final int t)
	{
		return ( RandomAccessibleInterval< ? extends RealType< ? > > ) data.getSequenceDescription().getImgLoader().getSetupImgLoader( nSetup ).getImage( t );
	}
	
	/** the planes were time points in the file and are z-planes now **/
	static void checkSwappedPixels(final AbstractSpimData< ? > data, final int nC, final int nPlanes)
	{
		for(int c = 0; c < nC; c++)
			for(int z = 0; z < nPlanes; z++)
				for(int y = 0; y < H; y += 7)
					for(int x = 0; x < W; x += 6)
						assertEquals( value( x, y, c, 0, z ), pixels( data, c, 0 ).getAt( x, y, z ).getRealDouble(), 0 );
	}
	
	@Test
	public void bioFormatsSwapped()
	{
		final int[] nAsked = new int[1];
		final IntPredicate yes = n -> { nAsked[0] = n; return true; };
		final AbstractSpimData< ? > data = SpimDataLoader.loadBioFormats( save( image( W, H, 2, 1, 7 ), "t7.tif" ), yes );
		assertEquals( 7, nAsked[0] );
		checkSizes( data, 2, 7, 1 );
		checkSwappedPixels( data, 2, 7 );
	}
	
	@Test
	public void bioFormatsNotSwapped()
	{
		final String sPath = save( image( W, H, 2, 1, 6 ), "t6.tif" );
		checkSizes( SpimDataLoader.loadBioFormats( sPath ), 2, 1, 6 );
		final AbstractSpimData< ? > data = SpimDataLoader.loadBioFormats( sPath, n -> false );
		checkSizes( data, 2, 1, 6 );
		assertEquals( value( 5, 4, 1, 0, 3 ), pixels( data, 1, 3 ).getAt( 5, 4, 0 ).getRealDouble(), 0 );
	}
	
	@Test
	public void bioFormatsAsksOnlyForTimeSeriesOfPlanes()
	{
		final IntPredicate never = n -> { throw new AssertionError( "asked" ); };
		checkSizes( SpimDataLoader.loadBioFormats( save( image( W, H, 1, 4, 1 ), "z4.tif" ), never ), 1, 4, 1 );
		checkSizes( SpimDataLoader.loadBioFormats( save( image( W, H, 1, 4, 3 ), "z4t3.tif" ), never ), 1, 4, 3 );
		checkSizes( SpimDataLoader.loadBioFormats( save( image( W, H, 1, 1, 1 ), "single.tif" ), never ), 1, 1, 1 );
	}
	
	/** images above 1024 x 1024 get resolution levels from another class **/
	@Test
	public void bioFormatsSwappedWithPyramid()
	{
		final boolean bBefore = BVBSettings.bLoadPyramidize;
		BVBSettings.bLoadPyramidize = true;
		try
		{
			final AbstractSpimData< ? > data = SpimDataLoader.loadBioFormats( save( image( 1100, 1050, 1, 1, 5 ), "big.tif" ), n -> true );
			checkSizes( data, 1, 5, 1 );
			assertTrue( ( ( bdv.ViewerImgLoader ) data.getSequenceDescription().getImgLoader() ).getSetupImgLoader( 0 ).numMipmapLevels() > 1 );
			assertEquals( value( 900, 700, 0, 0, 3 ), pixels( data, 0, 0 ).getAt( 900, 700, 3 ).getRealDouble(), 0 );
		}
		finally
		{
			BVBSettings.bLoadPyramidize = bBefore;
		}
	}
	
	@Test
	public void imagePlusSwapped()
	{
		final ImagePlus imp = image( W, H, 1, 1, 7 );
		imp.getCalibration().pixelDepth = 2.5;
		IJ.run( imp, "Fire", "" );
		imp.setDisplayRange( 1010, 1070 );
		final ImagePlus swapped = ImagePlusToSpimDataBvv.swapZT( imp );
		assertSame( "pixels are shared", imp.getStack().getPixels( 3 ), swapped.getStack().getPixels( 3 ) );
		assertEquals( 1010, swapped.getDisplayRangeMin(), 0 );
		assertEquals( 1070, swapped.getDisplayRangeMax(), 0 );
		assertEquals( 2.5, swapped.getCalibration().pixelDepth, 0 );
		assertEquals( "Fire", ImagePlusToSpimDataBvv.getProperLUTName( swapped.getLuts()[0] ) );
		final AbstractSpimData< ? > data = ImagePlusToSpimDataBvv.getSpimData( swapped );
		checkSizes( data, 1, 7, 1 );
		checkSwappedPixels( data, 1, 7 );
		//the image in Fiji stays a time series
		assertEquals( 1, imp.getNSlices() );
		assertEquals( 7, imp.getNFrames() );
	}
	
	@Test
	public void compositeImagePlusSwapped()
	{
		final CompositeImage imp = new CompositeImage( image( W, H, 2, 1, 7 ), CompositeImage.COMPOSITE );
		for(int c = 1; c <= 2; c++)
		{
			imp.setPosition( c, 1, 1 );
			imp.setDisplayRange( 1000 * c, 1000 * c + 77 );
		}
		final ImagePlus swapped = ImagePlusToSpimDataBvv.swapZT( imp );
		assertFalse( swapped == imp );
		for(int c = 0; c < 2; c++)
		{
			assertEquals( 1000 * (c + 1), swapped.getLuts()[c].min, 0 );
			assertEquals( 1000 * (c + 1) + 77, swapped.getLuts()[c].max, 0 );
			assertEquals( imp.getLuts()[c].getRGB( 255 ), swapped.getLuts()[c].getRGB( 255 ) );
		}
		final AbstractSpimData< ? > data = ImagePlusToSpimDataBvv.getSpimData( swapped );
		checkSizes( data, 2, 7, 1 );
		checkSwappedPixels( data, 2, 7 );
		assertEquals( 7, imp.getNFrames() );
	}
}
