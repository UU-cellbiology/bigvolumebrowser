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

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import org.junit.Test;

import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonData.Branch;

public class SWCImportTest
{
	@Test
	public void testBranchSplitting() throws IOException
	{
		final SWCImport swc = new SWCImport();
		final SkeletonData data = swc.read( "src/test/resources/swc/test_neuron.swc" );
		assertTrue( swc.getWarnings().isEmpty() );
		assertEquals( 13, data.numNodes() );
		assertEquals( 7, data.numBranches() );
		final List<Branch> br = data.branches();
		
		//soma: single node, no parent
		checkBranch( br.get( 0 ), 0, SkeletonData.TYPE_SOMA, 1, SkeletonData.NO_PARENT, -1 );
		assertEquals( 5.0, br.get( 0 ).radius( 0 ), 0.0 );
		//basal run up to the fork
		checkBranch( br.get( 1 ), 1, SkeletonData.TYPE_BASAL_DENDRITE, 3, 0, 0 );
		assertEquals( 15.0, br.get( 1 ).x( 2 ), 0.0 );
		//both fork children start at the last node of branch 1, in file order
		checkBranch( br.get( 2 ), 2, SkeletonData.TYPE_BASAL_DENDRITE, 2, 1, 2 );
		assertEquals( 5.0, br.get( 2 ).y( 0 ), 0.0 );
		checkBranch( br.get( 3 ), 3, SkeletonData.TYPE_BASAL_DENDRITE, 2, 1, 2 );
		assertEquals( -5.0, br.get( 3 ).y( 0 ), 0.0 );
		assertEquals( -10.0, br.get( 3 ).y( 1 ), 0.0 );
		//axon
		checkBranch( br.get( 4 ), 4, SkeletonData.TYPE_AXON, 2, 0, 0 );
		//apical, then a new branch where the type changes
		checkBranch( br.get( 5 ), 5, SkeletonData.TYPE_APICAL_DENDRITE, 2, 0, 0 );
		checkBranch( br.get( 6 ), 6, SkeletonData.TYPE_BASAL_DENDRITE, 1, 5, 1 );
	}
	
	@Test
	public void testColors() throws IOException
	{
		final SWCImport swc = new SWCImport();
		SkeletonData data = swc.read( "src/test/resources/swc/test_neuron.swc" );
		assertTrue( data.hasColors() );
		assertEquals( SkeletonData.typeColor( SkeletonData.TYPE_AXON ), data.getBranch( 4 ).argb( 1, 0 ) );
		
		swc.bColorByType = false;
		data = swc.read( "src/test/resources/swc/test_neuron.swc" );
		assertFalse( data.hasColors() );
		assertFalse( data.getBranch( 0 ).hasColor() );
	}
	
	@Test
	public void testBadInput() throws IOException
	{
		final String text = 
				"1 1 0 0 0 1 -1\n" +
				"2,3,1,0,0,1,1\n" +             // commas
				"3.0 3 2 0 0 1 2.0\n" +         // ids written as doubles
				"3 3 9 9 9 1 2\n" +             // repeated id
				"4 3 1 1\n" +                   // short line
				"5 3 a b c 1 1\n" +             // not numbers
				"6 3 5 5 5 1 99\n" +            // missing parent: new root
				"7 3 0 0 0 1 8\n" +             // loop 7 <-> 8
				"8 3 0 0 0 1 7\n" +
				"9 2 1 1 1 1 0  # comment, parent 0 as root\n";
		final SWCImport swc = new SWCImport();
		final SkeletonData data = swc.read( new StringReader( text ) );
		//repeated id, short line, numbers, missing parent, loop
		assertEquals( swc.getWarnings().toString(), 5, swc.getWarnings().size() );
		//kept and connected: 1, 2, 3, 6, 9 (7 and 8 are a loop)
		//branches: 1 (soma type), 2-3, and roots 6 and 9
		assertEquals( 5, data.numNodes() );
		assertEquals( 4, data.numBranches() );
		assertArrayEquals( new double[] {1, 0, 0}, new double[] {data.getBranch( 1 ).x( 0 ), data.getBranch( 1 ).y( 0 ), data.getBranch( 1 ).z( 0 )}, 0.0 );
		assertEquals( 2, data.getBranch( 1 ).size() );
	}
	
	@Test
	public void testEmpty() throws IOException
	{
		final SkeletonData data = new SWCImport().read( new StringReader( "# nothing\n\n" ) );
		assertTrue( data.isEmpty() );
		assertNull( data.getNodesBounds() );
	}
	
	@Test
	public void testLongChain() throws IOException
	{
		//no recursion: a 100k node chain must not overflow the stack
		final int n = 100000;
		final StringBuilder sb = new StringBuilder();
		for(int i = 1; i <= n; i++)
		{
			sb.append( i ).append( " 3 " ).append( i ).append( " 0 0 1 " ).append( i == 1 ? -1 : i - 1 ).append( '\n' );
			//a side branch every 1000 nodes
			if(i % 1000 == 0)
			{
				sb.append( n + i ).append( " 3 " ).append( i ).append( " 1 0 1 " ).append( i ).append( '\n' );
			}
		}
		final SkeletonData data = new SWCImport().read( new StringReader( sb.toString() ) );
		assertEquals( n + n / 1000, data.numNodes() );
		//99 forks split the chain into 100 runs, plus 99 side branches;
		//the side branch at the last node is its only child, so it continues the last run
		assertEquals( 100 + 99, data.numBranches() );
	}
	
	static void checkBranch( final Branch b, final int id, final int type, final int size, final int parentId, final int parentNode )
	{
		assertEquals( id, b.getId() );
		assertEquals( type, b.getType() );
		assertEquals( size, b.size() );
		assertEquals( parentId, b.getParentId() );
		if(parentId != SkeletonData.NO_PARENT)
			assertEquals( parentNode, b.getParentNode() );
	}
}
