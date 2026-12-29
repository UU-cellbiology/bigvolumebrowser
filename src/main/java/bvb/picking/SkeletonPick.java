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
package bvb.picking;

import bvb.shapes.SkeletonShape;

/** Result of picking a skeleton: the branch and node a click lands on. See {@link SkeletonPicker}. **/
public class SkeletonPick
{
	public SkeletonShape shape;
	
	/** id of the branch hit, as in {@link bvb.shapes.SkeletonData#addBranch} **/
	public int branchId;
	
	/** index, within the branch, of the node nearest to the click **/
	public int node;
	
	/** 
	 * the segment hit, from node {@code segment} to node {@code segment + 1} of the branch; 
	 * -1 if a node sphere or the join to the parent branch was hit (then use {@link #node}) 
	 **/
	public int segment = -1;
	
	/** where along {@link #segment} the click is, 0 (at its first node) to 1 (at the next), measured on the screen **/
	public double fraction;
	
	/** the point of the skeleton's centre line nearest to the click, in world coordinates **/
	public final double [] world = new double[3];
	
	/** distance from the click to the centre line on the screen, pixels **/
	public double distance;
	
	/** distance from the click to the drawn outline on the screen, pixels (0 on the shape) **/
	public double gap;
	
	/** true if the click is on the drawn tube, line or node sphere; false if only within the click tolerance **/
	public boolean onShape;
	
	/** 0 at the near clipping plane, 1 at the far one **/
	public double depth;
	
	@Override
	public String toString()
	{
		final String seg = segment < 0 ? "" : String.format( ", segment %d at %.2f", segment, fraction );
		return String.format( "SkeletonPick[%s, branch %d, node %d%s, world (%.3f, %.3f, %.3f), %.1f px%s, depth %.4f]", 
				shape, branchId, node, seg, world[0], world[1], world[2], distance, onShape ? " on shape" : " near", depth );
	}
}
