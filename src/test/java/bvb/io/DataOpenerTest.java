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
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

import org.janelia.saalfeldlab.n5.ij.N5ScalePyramidExporter;
import org.junit.BeforeClass;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import bdv.viewer.Source;
import ij.IJ;
import ij.ImagePlus;
import net.imglib2.RandomAccess;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.RealType;

/** Headless part of {@link DataOpener}: finding the image in N5 / Zarr containers and building its sources. **/
public class DataOpenerTest
{
	@ClassRule
	public static TemporaryFolder tmp = new TemporaryFolder();
	
	static ImagePlus imp;
	
	static File zarr, n5, twoImages;
	
	@BeforeClass
	public static void writeFixtures() throws Exception
	{
		imp = IJ.createImage( "t", "16-bit ramp", 64, 48, 20 );
		//make it vary along y and z too
		for(int z = 1; z <= 20; z++)
		{
			imp.setSlice( z );
			final short [] px = ( short [] ) imp.getProcessor().getPixels();
			for(int y = 0; y < 48; y++)
				for(int x = 0; x < 64; x++)
					px[x + y * 64] = ( short ) (x + 100 * y + 10000 * (z - 1) / 10);
		}
		imp.getCalibration().pixelWidth = 0.5;
		imp.getCalibration().pixelHeight = 0.5;
		imp.getCalibration().pixelDepth = 2.0;
		imp.getCalibration().setUnit( "um" );
		zarr = new File( tmp.getRoot(), "img.zarr" );
		n5 = new File( tmp.getRoot(), "img.n5" );
		twoImages = new File( tmp.getRoot(), "two.n5" );
		write( zarr.getAbsolutePath(), "", N5ScalePyramidExporter.ZARR2_FORMAT );
		write( n5.getAbsolutePath(), "", N5ScalePyramidExporter.N5_FORMAT );
		write( twoImages.getAbsolutePath(), "a", N5ScalePyramidExporter.N5_FORMAT );
		write( twoImages.getAbsolutePath(), "b", N5ScalePyramidExporter.N5_FORMAT );
	}
	
	static void write(final String root, final String dataset, final String format)
	{
		new N5ScalePyramidExporter( imp, root, dataset, format, "16", true, N5ScalePyramidExporter.DOWN_AVERAGE, "OME-NGFF", 
				N5ScalePyramidExporter.RAW_COMPRESSION ).run();
	}
	
	@Test
	public void testOmeZarrAndN5() throws IOException
	{
		for(final File f : new File[] {zarr, n5})
		{
			final N5ViewerBVB.N5Sources s = DataOpener.readN5( f.getAbsolutePath() );
			assertEquals( f.getName(), 1, s.srcs.size() );
			checkSource( s.srcs.get( 0 ) );
		}
	}
	
	/** pixels and voxel to world transform match the image that was written **/
	static void checkSource(final Source< ? > src)
	{
		assertTrue( "several levels", src.getNumMipmapLevels() > 1 );
		@SuppressWarnings( "unchecked" )
		final RandomAccessibleInterval< RealType< ? > > rai = ( RandomAccessibleInterval< RealType< ? > > ) src.getSource( 0, 0 );
		assertEquals( 64, rai.dimension( 0 ) );
		assertEquals( 48, rai.dimension( 1 ) );
		assertEquals( 20, rai.dimension( 2 ) );
		final RandomAccess< RealType< ? > > ra = rai.randomAccess();
		final int [][] points = { {0, 0, 0}, {63, 47, 19}, {10, 20, 5}, {33, 7, 12} };
		for(final int [] p : points)
		{
			ra.setPosition( p );
			assertEquals( p[0] + 100 * p[1] + 10000 * p[2] / 10, ra.get().getRealDouble(), 0 );
		}
		final AffineTransform3D t = new AffineTransform3D();
		src.getSourceTransform( 0, 0, t );
		final double [] w = new double[3];
		t.apply( new double [] {10, 20, 5}, w );
		assertEquals( 5.0, w[0], 1e-6 );
		assertEquals( 10.0, w[1], 1e-6 );
		assertEquals( 10.0, w[2], 1e-6 );
		//a coarser level covers the same world space with bigger voxels
		src.getSourceTransform( 0, 1, t );
		assertTrue( "level 1 voxels are bigger", t.get( 0, 0 ) > 0.5 + 1e-6 );
	}
	
	@Test
	public void testSeveralImages() throws IOException
	{
		try
		{
			DataOpener.readN5( twoImages.getAbsolutePath() );
			fail( "several images should need a path" );
		}
		catch(final IllegalArgumentException e)
		{
			//one line per image path
			final String [] lines = e.getMessage().split( "\n" );
			assertEquals( e.getMessage(), 3, lines.length );
			assertTrue( e.getMessage(), lines[1].trim().endsWith( "a" ) && lines[2].trim().endsWith( "b" ) );
		}
		//the path of one picks it
		final N5ViewerBVB.N5Sources s = DataOpener.readN5( new File( twoImages, "b" ).getAbsolutePath() );
		assertEquals( 1, s.srcs.size() );
		checkSource( s.srcs.get( 0 ) );
	}
	
	@Test
	public void testBadLocations() throws IOException
	{
		try
		{
			DataOpener.open( null, new File( tmp.getRoot(), "missing.tif" ).getAbsolutePath() );
			fail( "missing file" );
		}
		catch(final FileNotFoundException e)
		{
			//expected
		}
		final File plain = tmp.newFolder( "plain" );
		try
		{
			DataOpener.open( null, plain.getAbsolutePath() );
			fail( "plain folder" );
		}
		catch(final IllegalArgumentException e)
		{
			assertTrue( e.getMessage(), e.getMessage().contains( "not an OME-Zarr" ) );
		}
		assertTrue( DataOpener.isZarrOrN5Folder( zarr ) );
		assertTrue( DataOpener.isZarrOrN5Folder( n5 ) );
	}
}
