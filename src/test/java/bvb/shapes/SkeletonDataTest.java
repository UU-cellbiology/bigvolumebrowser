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
package bvb.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.List;

import org.junit.Test;

public class SkeletonDataTest
{
	static double [] line(final double x)
	{
		return new double [] {x, 0, 0, x, 1, 0};
	}
	
	@Test
	public void testSplitTrees()
	{
		final SkeletonData data = new SkeletonData();
		//tree A: 1 <- 2 <- 3, with child 4 added before its parent 5
		data.addBranch( 1, line( 0 ), null, null, SkeletonData.NO_PARENT, 0, 0 );
		data.addBranch( 2, line( 1 ), null, null, 1, 1, 0 );
		data.addBranch( 10, line( 5 ), null, null, SkeletonData.NO_PARENT, 0, 0 );
		data.addBranch( 3, line( 2 ), null, null, 2, 1, 0 );
		data.addBranch( 4, line( 3 ), null, null, 5, 1, 0 );
		data.addBranch( 5, line( 4 ), null, null, 1, 0, 0 );
		//missing parent: own tree
		data.addBranch( 20, line( 6 ), null, null, 99, 0, 0 );
		//parent loop: own tree
		data.addBranch( 30, line( 7 ), null, null, 31, 0, 0 );
		data.addBranch( 31, line( 8 ), null, null, 30, 0, 0 );
		
		final List<SkeletonData> trees = data.splitTrees();
		assertEquals( 4, trees.size() );
		final SkeletonData a = trees.get( 0 );
		assertEquals( 5, a.numBranches() );
		assertEquals( 10, a.numNodes() );
		for(final int id : new int [] {1, 2, 3, 4, 5})
			assertNotNull( a.getBranch( id ) );
		assertEquals( 1, trees.get( 1 ).numBranches() );
		assertNotNull( trees.get( 1 ).getBranch( 10 ) );
		assertNotNull( trees.get( 2 ).getBranch( 20 ) );
		assertEquals( 2, trees.get( 3 ).numBranches() );
		
		int total = 0;
		for(final SkeletonData t : trees)
			total += t.numNodes();
		assertEquals( data.numNodes(), total );
	}
}
