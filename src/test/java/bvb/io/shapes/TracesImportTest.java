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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.TreeMap;
import java.util.zip.GZIPOutputStream;

import org.junit.Test;

import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonData.Branch;

public class TracesImportTest
{
	static final String FILE = "src/test/resources/swc/test_paths.traces";
	
	@Test
	public void testPaths() throws IOException
	{
		final TracesImport traces = new TracesImport();
		final TreeMap<Integer, SkeletonData> frames = traces.read( FILE );
		assertEquals( "µm", traces.getUnits() );
		//empty path 5 is the only warning
		assertEquals( traces.getWarnings().toString(), 1, traces.getWarnings().size() );
		assertTrue( traces.getWarnings().get( 0 ).contains( "path 5" ) );
		
		assertEquals( 2, frames.size() );
		final SkeletonData f1 = frames.get( 1 );
		//paths 1-4 (5 is empty, 6 is the fit of 2)
		assertEquals( 4, f1.numBranches() );
		assertNull( f1.getBranch( 5 ) );
		assertNull( f1.getBranch( 6 ) );
		
		//path 1: own color with alpha, radii
		final Branch b1 = f1.getBranch( 1 );
		assertEquals( SkeletonData.NO_PARENT, b1.getParentId() );
		assertEquals( 0x80FF0000, b1.argb( 0, 0 ) );
		assertEquals( 1.0, b1.radius( 3 ), 0.0 );
		assertEquals( 3, b1.getType() );
		
		//path 2: fitted nodes in use, joined at node 2 of path 1 (x = 20), type color
		final Branch b2 = f1.getBranch( 2 );
		assertEquals( 3, b2.size() );
		assertEquals( 20.5, b2.x( 1 ), 0.0 );
		assertEquals( 0.5, b2.radius( 0 ), 0.0 );
		assertEquals( 1, b2.getParentId() );
		assertEquals( 2, b2.getParentNode() );
		assertEquals( SkeletonData.typeColor( 3 ), b2.argb( 0, 0 ) );
		
		//path 3: index only, pixel coordinates times spacing, named color
		final Branch b3 = f1.getBranch( 3 );
		assertEquals( 1, b3.getParentId() );
		assertEquals( 1, b3.getParentNode() );
		assertEquals( 10.0, b3.x( 0 ), 0.0 );
		assertEquals( -5.0, b3.y( 0 ), 0.0 );
		assertEquals( 2.0, b3.z( 1 ), 0.0 );
		assertEquals( 0xFFFF0000, b3.argb( 0, 0 ) );
		assertFalse( b3.radius( 0 ) > 0 );
		
		//path 4: end join turned into a start join, nodes reversed
		final Branch b4 = f1.getBranch( 4 );
		assertEquals( 1, b4.getParentId() );
		assertEquals( 3, b4.getParentNode() );
		assertEquals( 10.0, b4.y( 0 ), 0.0 );
		assertEquals( 20.0, b4.y( 1 ), 0.0 );
		
		//frame 2
		final SkeletonData f2 = frames.get( 2 );
		assertEquals( 1, f2.numBranches() );
		assertEquals( SkeletonData.TYPE_AXON, f2.getBranch( 7 ).getType() );
		
		//all paths of frame 1 form one tree (neuron)
		assertEquals( 1, f1.splitTrees().size() );
		assertEquals( "Path 3", traces.getBranchNames().get( 3 ) );
	}
	
	@Test
	public void testGzip() throws IOException
	{
		final byte[] plain = Files.readAllBytes( Paths.get( FILE ) );
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream( bytes ))
		{
			gz.write( plain );
		}
		final TreeMap<Integer, SkeletonData> frames = new TracesImport().read( new ByteArrayInputStream( bytes.toByteArray() ) );
		assertEquals( 2, frames.size() );
		assertEquals( 4, frames.get( 1 ).numBranches() );
	}
	
	@Test
	public void testNoColorByType() throws IOException
	{
		final TracesImport traces = new TracesImport();
		traces.bColorByType = false;
		final SkeletonData f1 = traces.read( FILE ).get( 1 );
		assertTrue( f1.getBranch( 1 ).hasColor() );
		assertFalse( f1.getBranch( 2 ).hasColor() );
	}
	
	@Test
	public void testNoExternalEntities() throws IOException
	{
		//an external entity must not be fetched or expanded
		final String xml = "<?xml version=\"1.0\"?>\n<!DOCTYPE tracings [ <!ENTITY ext SYSTEM \"file:///etc/hostname\"> ]>\n"
				+ "<tracings><samplespacing x=\"1\" y=\"1\" z=\"1\" units=\"&ext;\"/></tracings>";
		final TracesImport traces = new TracesImport();
		try
		{
			traces.read( new ByteArrayInputStream( xml.getBytes( StandardCharsets.UTF_8 ) ) );
		}
		catch ( IOException e )
		{
			return; // refusing is fine too
		}
		assertEquals( "", traces.getUnits().trim() );
	}
	
	@Test
	public void testNotXML()
	{
		try
		{
			new TracesImport().read( new ByteArrayInputStream( "1 1 0 0 0 1 -1".getBytes( StandardCharsets.UTF_8 ) ) );
			fail( "expected IOException" );
		}
		catch ( IOException e )
		{
			//expected
		}
	}
}
