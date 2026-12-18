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
package bvb.examples;

import java.io.File;

import bvb.core.BigVolumeBrowser;
import ij.ImageJ;

/** Opens SWC files (neuron tracings) as skeletons, the same way as 
 * the Add Shapes panel or dropping the files on the BVB window. 
 * Pass file paths as arguments, otherwise a small test neuron is opened. **/
public class Example006SWC
{
	public static void main( final String[] args )
	{
		new ImageJ();
		
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "SWC" );
		
		//final String[] files = args.length > 0 ? args : new String[] {"src/test/resources/swc/test_neuron.swc"};
		final String[] files = args.length > 0 ? args : new String[] {"/home/eugene/Desktop/projects/SNT/data/exOP/OP.swc"};

		for(final String f : files)
		{
			bvb.bvbCards.panelAddShapes.loadSkeletonFile( new File( f ) );
		}
	}
}
