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
package bvb.io.shapes;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.TreeMap;

import org.junit.Test;

import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonData.Branch;

public class BigTraceImportTest
{
	static final String ROIS = "src/test/resources/swc/test_btrois.csv";
	static final String INTERPOLATED = "src/test/resources/swc/test_interpolated.csv";
	
	@Test
	public void testDetect()
	{
		assertEquals( BigTraceImport.FORMAT_ROIS, BigTraceImport.detectFormat( new File( ROIS ) ) );
		assertEquals( BigTraceImport.FORMAT_INTERPOLATED, BigTraceImport.detectFormat( new File( INTERPOLATED ) ) );
		assertEquals( BigTraceImport.FORMAT_ROIS, BigTraceImport.detectFormat( "BigTrace_ROIs,version,0.5.1" ) );
		assertEquals( BigTraceImport.FORMAT_UNKNOWN, BigTraceImport.detectFormat( "x,y,z" ) );
		assertEquals( BigTraceImport.FORMAT_UNKNOWN, BigTraceImport.detectFormat( (String) null ) );
	}
	
	@Test
	public void testROIs() throws IOException
	{
		final BigTraceImport bt = new BigTraceImport();
		final TreeMap<Integer, SkeletonData> tps = bt.read( ROIS );
		assertEquals( BigTraceImport.FORMAT_ROIS, bt.getFormat() );
		assertEquals( "micron", bt.getUnits() );
		//the plane is the only warning
		assertEquals( bt.getWarnings().toString(), 1, bt.getWarnings().size() );
		assertTrue( bt.getWarnings().get( 0 ).contains( "Plane" ) );
		
		assertEquals( 2, tps.size() );
		final SkeletonData t0 = tps.get( 0 );
		assertEquals( 2, t0.numBranches() );
		assertNull( t0.getBranch( 4 ) );
		
		//line trace: segments joined without repeating vertices, voxels x voxel size
		final Branch b1 = t0.getBranch( 1 );
		assertEquals( 5, b1.size() );
		assertEquals( 0.5, b1.x( 1 ), 1e-12 );
		assertEquals( 1.0, b1.y( 4 ), 1e-12 );
		assertEquals( 2.0, b1.z( 4 ), 1e-12 );
		//radius: thickness / 2 x smallest voxel size
		assertEquals( 1.0, b1.radius( 0 ), 1e-12 );
		assertEquals( 0xFFFF0600, b1.argb( 0, 0 ) );
		assertEquals( SkeletonData.NO_PARENT, b1.getParentId() );
		
		//point: point color and size
		final Branch b2 = t0.getBranch( 2 );
		assertEquals( 1, b2.size() );
		assertEquals( 5.0, b2.x( 0 ), 1e-12 );
		assertEquals( 2.0, b2.z( 0 ), 1e-12 );
		assertEquals( 1.5, b2.radius( 0 ), 1e-12 );
		assertEquals( 0x80FF0000, b2.argb( 0, 0 ) );
		
		//time point 2: polyline with group colors, single vertex trace
		final SkeletonData t2 = tps.get( 2 );
		assertEquals( 2, t2.numBranches() );
		assertEquals( 2, t2.getBranch( 3 ).size() );
		assertEquals( 0xFFFFFF00, t2.getBranch( 3 ).argb( 0, 0 ) );
		assertEquals( 1, t2.getBranch( 5 ).size() );
		
		assertEquals( "trace1", bt.getBranchNames().get( 1 ) );
		assertEquals( "polyl3", bt.getBranchNames().get( 3 ) );
		assertNull( bt.getBranchNames().get( 4 ) );
	}
	
	@Test
	public void testSmoothing() throws IOException
	{
		final String file = new String( java.nio.file.Files.readAllBytes( java.nio.file.Paths.get( ROIS ) ), "UTF-8" );
		final String smooth = file.replace( "ROI Shape Interpolation,0", "ROI Shape Interpolation,1" );
		final Branch b = new BigTraceImport().read( new StringReader( smooth ) ).get( 0 ).getBranch( 1 );
		//ends stay, the corner (2,0,0) is averaged with its neighbors
		assertEquals( 0.0, b.x( 0 ), 1e-12 );
		assertEquals( 1.0, b.y( 4 ), 1e-12 );
		assertEquals( (1.0 + 2.0 + 2.0) / 3 * 0.5, b.x( 2 ), 1e-12 );
		assertEquals( (0.0 + 0.0 + 1.0) / 3 * 0.5, b.y( 2 ), 1e-12 );
		
		final BigTraceImport raw = new BigTraceImport();
		raw.bSmooth = false;
		assertEquals( 1.0, raw.read( new StringReader( smooth ) ).get( 0 ).getBranch( 1 ).x( 2 ), 1e-12 );
	}
	
	@Test
	public void testSmoothWindow()
	{
		final double [][] pts = new double [7][];
		for(int i = 0; i < 7; i++)
			pts[i] = new double [] {i, i % 2, 0};
		final double [][] s = BigTraceImport.smooth( pts, 5 );
		assertArrayEquals( pts[0], s[0], 0 );
		assertArrayEquals( pts[6], s[6], 0 );
		//window shrinks to 3 next to the ends, 5 in the middle
		assertEquals( (0 + 1 + 0) / 3.0, s[1][1], 1e-12 );
		assertEquals( (1 + 0 + 1 + 0 + 1) / 5.0, s[3][1], 1e-12 );
		assertEquals( 3.0, s[3][0], 1e-12 );
	}
	
	@Test
	public void testInterpolated() throws IOException
	{
		final BigTraceImport bt = new BigTraceImport();
		final TreeMap<Integer, SkeletonData> tps = bt.read( INTERPOLATED );
		assertEquals( BigTraceImport.FORMAT_INTERPOLATED, bt.getFormat() );
		assertTrue( bt.getWarnings().toString(), bt.getWarnings().isEmpty() );
		assertEquals( 2, tps.size() );
		final Branch b1 = tps.get( 0 ).getBranch( 1 );
		assertEquals( 3, b1.size() );
		assertEquals( 0.5, b1.x( 1 ), 0 );
		assertEquals( 0.5, b1.radius( 2 ), 0 );
		//two groups: colored by group
		assertEquals( BigTraceImport.groupColor( 0 ), b1.argb( 0, 0 ) );
		//name with a comma, time point from the last column
		final Branch b2 = tps.get( 1 ).getBranch( 2 );
		assertEquals( 2, b2.size() );
		assertEquals( 0.25, b2.radius( 0 ), 0 );
		assertEquals( BigTraceImport.groupColor( 1 ), b2.argb( 0, 0 ) );
		assertEquals( "name,with comma", bt.getBranchNames().get( 2 ) );
	}
	
	@Test
	public void testOneGroupNoColor() throws IOException
	{
		final String csv = "ROI_Number,X_coord,Y_coord,Z_coord,Radius,ROI_Name,ROI_Type,ROI_Group,ROI_TimePoint\n"
				+ "1,0,0,0,0.5,a,LineTrace,g,0\n1,1,0,0,0.5,a,LineTrace,g,0\n";
		assertFalse( new BigTraceImport().read( new StringReader( csv ) ).get( 0 ).getBranch( 1 ).hasColor() );
	}
	
	@Test
	public void testErrors()
	{
		final String [] bad = new String [] {
				"x,y,z\n1,2,3\n",
				"BigTrace_groups,version,1.0.0\nEnd of BigTrace Groups\n",
				"BigTrace_ROIs,version,1.0.0\nImageVoxelWidth,1\nImageVoxelHeight,1\nImageVoxelDepth,1\nBT_Roi,1\nType,Polyline\nVertices,3\n0,0,0\n1,1,1\n",
				"BigTrace_ROIs,version,1.0.0\nBT_Roi,1\nType,Polyline\nVertices,2\n0,0,0\n1,abc,1\n"
		};
		for(final String s : bad)
		{
			try
			{
				new BigTraceImport().read( new StringReader( s ) );
				fail( "expected IOException for " + s );
			}
			catch ( IOException e )
			{
				//expected
			}
		}
	}
}
