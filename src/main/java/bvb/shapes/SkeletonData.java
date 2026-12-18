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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.imglib2.FinalRealInterval;
import net.imglib2.RealInterval;

/**
 * Plain container of a skeleton (for example, a traced neuron) made of branches.
 * A branch is an unbranched run of nodes. It can start at a node of another (parent) branch.
 * <p>
 * Coordinates are world (calibrated) coordinates, the same space as the other shapes and sources in BVB.
 * <p>
 * Each {@link #addBranch} call copies its arrays, so the caller can reuse them.
 * A SkeletonData is not thread-safe: fill it on one thread, then hand it to BVB
 * ({@code BigVolumeBrowser.addSkeleton} / {@code replaceSkeleton}) and do not change it after.
 * <p>
 * A branch with a single node is drawn as a sphere with that node's radius (for example, a soma).
 */
public class SkeletonData
{
	/** branch types, the same as SWC types **/
	public static final int TYPE_UNDEFINED = 0;
	public static final int TYPE_SOMA = 1;
	public static final int TYPE_AXON = 2;
	public static final int TYPE_BASAL_DENDRITE = 3;
	public static final int TYPE_APICAL_DENDRITE = 4;
	
	/** parentId value for a branch without a parent **/
	public static final int NO_PARENT = -1;
	
	/** colors by type: undefined, soma, axon, basal dendrite, apical dendrite, then custom types **/
	private static final int[] TYPE_COLORS = new int[] {
			0xFFA0A0A0, // undefined: gray
			0xFFFFFFFF, // soma: white
			0xFF4F9DFF, // axon: blue
			0xFFFF5A50, // basal dendrite: red
			0xFFE85AFF, // apical dendrite: magenta
			0xFFFFD54F, // custom: yellow
			0xFF4DD0C8, // custom: cyan
			0xFFFF9F43, // custom: orange
			0xFF7ED957  // custom: green
	};
	
	/** default ARGB color of a branch type (SWC type), used to color by type **/
	public static int typeColor(final int type)
	{
		if(type < 0)
			return TYPE_COLORS[0];
		if(type < TYPE_COLORS.length)
			return TYPE_COLORS[type];
		//other custom types cycle through the custom colors
		return TYPE_COLORS[5 + ( type - 5 ) % ( TYPE_COLORS.length - 5 )];
	}

	/** one unbranched run of nodes **/
	public static final class Branch
	{
		final int id;
		
		final double[] xyz;
		
		final double[] radius;
		
		final int[] argb;
		
		final int parentId;
		
		final int parentNode;
		
		final int type;

		Branch(final int id, final double[] xyz, final double[] radius, final int[] argb, final int parentId, final int parentNode, final int type)
		{
			this.id = id;
			this.xyz = xyz;
			this.radius = radius;
			this.argb = argb;
			this.parentId = parentId;
			this.parentNode = parentNode;
			this.type = type;
		}
		
		public int getId()
		{
			return id;
		}

		/** number of nodes **/
		public int size()
		{
			return xyz.length / 3;
		}
		
		public double x(final int node) { return xyz[node * 3]; }
		
		public double y(final int node) { return xyz[node * 3 + 1]; }
		
		public double z(final int node) { return xyz[node * 3 + 2]; }
		
		/** node radius, or 0 if no radii were given **/
		public double radius(final int node)
		{
			return radius == null ? 0.0 : radius[node];
		}
		
		/** true if the branch has its own colors **/
		public boolean hasColor()
		{
			return argb != null;
		}
		
		/** node color as ARGB, or the given default if the branch has no colors **/
		public int argb(final int node, final int defaultARGB)
		{
			if(argb == null)
				return defaultARGB;
			if(argb.length == 1)
				return argb[0];
			return argb[node];
		}
		
		public int getParentId()
		{
			return parentId;
		}
		
		public int getParentNode()
		{
			return parentNode;
		}
		
		public int getType()
		{
			return type;
		}
	}
	
	private final LinkedHashMap<Integer, Branch> branches = new LinkedHashMap<>();
	
	private int nTotalNodes = 0;
	
	/**
	 * Adds a branch (an unbranched run of nodes).
	 * 
	 * @param id unique id of the branch in this skeleton (for example, SNT path ID)
	 * @param xyz node coordinates x0,y0,z0,x1,y1,z1,... (world units), at least one node
	 * @param radius node radii (one per node), or null. Radii of 0 or less (or null) are drawn with a default radius.
	 * @param argb node colors as ARGB (as in java.awt.Color.getRGB(), alpha 255 is opaque): 
	 * one per node, one value for the whole branch, or null to use the shape color.
	 * @param parentId id of the parent branch or {@link #NO_PARENT}. The parent can be added later.
	 * @param parentNode index of the node in the parent branch where this branch starts (ignored without a parent)
	 * @param type branch type, see TYPE_* (SWC types)
	 * @return this, to chain calls
	 */
	public SkeletonData addBranch(final int id, final double[] xyz, final double[] radius, final int[] argb, final int parentId, final int parentNode, final int type)
	{
		if(xyz == null || xyz.length < 3 || xyz.length % 3 != 0)
		{
			throw new IllegalArgumentException("Branch " + id + ": xyz must hold 3 values per node, at least one node.");
		}
		final int nNodes = xyz.length / 3;
		if(radius != null && radius.length != nNodes)
		{
			throw new IllegalArgumentException("Branch " + id + ": radius must have one value per node (" + nNodes + "), got " + radius.length + ".");
		}
		if(argb != null && argb.length != 1 && argb.length != nNodes)
		{
			throw new IllegalArgumentException("Branch " + id + ": argb must have one value or one per node (" + nNodes + "), got " + argb.length + ".");
		}
		if(branches.containsKey( id ))
		{
			throw new IllegalArgumentException("Branch id " + id + " was already added.");
		}
		for(int i = 0; i < xyz.length; i++)
		{
			if(!Double.isFinite( xyz[i] ))
			{
				throw new IllegalArgumentException("Branch " + id + ": coordinate " + i + " is not finite.");
			}
		}
		final Branch br = new Branch(id, 
				xyz.clone(), 
				radius == null ? null : radius.clone(), 
				argb == null ? null : argb.clone(), 
				parentId, parentNode, type);
		branches.put( id, br );
		nTotalNodes += nNodes;
		return this;
	}
	
	/**
	 * Splits the skeleton into connected trees: one SkeletonData per root branch 
	 * with all its descendants, in the order the trees first appear. 
	 * A branch whose parent is missing (or that is part of a parent loop) starts its own tree.
	 * Branch data is shared, not copied (it cannot be changed).
	 */
	public List<SkeletonData> splitTrees()
	{
		final Map<Integer, Integer> rootOf = new HashMap<>();
		final LinkedHashMap<Integer, SkeletonData> trees = new LinkedHashMap<>();
		for(final Branch br : branches.values())
		{
			final int root = findRoot( br.id, rootOf );
			final SkeletonData tree = trees.computeIfAbsent( root, r -> new SkeletonData() );
			tree.branches.put( br.id, br );
			tree.nTotalNodes += br.size();
		}
		return new ArrayList<>( trees.values() );
	}
	
	/** root branch id of the tree of a branch **/
	private int findRoot(final int id, final Map<Integer, Integer> rootOf)
	{
		final List<Integer> chain = new ArrayList<>();
		final Set<Integer> seen = new HashSet<>();
		int current = id;
		int root;
		while(true)
		{
			final Integer known = rootOf.get( current );
			if(known != null)
			{
				root = known;
				break;
			}
			if(!seen.add( current ))
			{
				//parent loop: the branch we started from is the root
				root = id;
				break;
			}
			chain.add( current );
			final Branch br = branches.get( current );
			if(br.parentId == NO_PARENT || br.parentId == current || !branches.containsKey( br.parentId ))
			{
				root = current;
				break;
			}
			current = br.parentId;
		}
		for(final Integer c : chain)
			rootOf.put( c, root );
		return root;
	}
	
	/** adds a branch of one color **/
	public SkeletonData addBranch(final int id, final double[] xyz, final double[] radius, final int argb, final int parentId, final int parentNode, final int type)
	{
		return addBranch(id, xyz, radius, new int[] {argb}, parentId, parentNode, type);
	}
	
	public int numBranches()
	{
		return branches.size();
	}
	
	public int numNodes()
	{
		return nTotalNodes;
	}
	
	public boolean isEmpty()
	{
		return branches.isEmpty();
	}
	
	/** branch with this id or null **/
	public Branch getBranch(final int id)
	{
		return branches.get( id );
	}
	
	/** branches in the order they were added **/
	public List<Branch> branches()
	{
		return Collections.unmodifiableList( new ArrayList<>(branches.values()) );
	}
	
	/**
	 * Returns a copy with new colors for some branches; positions, radii, parents 
	 * and types are shared (not copied). Ids that are not in this skeleton are ignored.
	 * @param colors branch id → ARGB: one value for the whole branch, one per node, 
	 * or null to remove the branch colors (the shape color is used)
	 */
	public SkeletonData withBranchColors(final Map<Integer, int[]> colors)
	{
		final SkeletonData out = new SkeletonData();
		for(final Branch br : branches.values())
		{
			Branch nb = br;
			if(colors.containsKey( br.id ))
			{
				final int[] argb = colors.get( br.id );
				if(argb != null && argb.length != 1 && argb.length != br.size())
				{
					throw new IllegalArgumentException("Branch " + br.id + ": argb must have one value or one per node (" + br.size() + "), got " + argb.length + ".");
				}
				nb = new Branch(br.id, br.xyz, br.radius, argb == null ? null : argb.clone(), br.parentId, br.parentNode, br.type);
			}
			out.branches.put( nb.id, nb );
		}
		out.nTotalNodes = nTotalNodes;
		return out;
	}
	
	/** true if at least one branch has colors **/
	public boolean hasColors()
	{
		for(final Branch br : branches.values())
		{
			if(br.argb != null)
				return true;
		}
		return false;
	}
	
	/** bounding box of the nodes (radii not included), null if empty **/
	public RealInterval getNodesBounds()
	{
		if(branches.isEmpty())
			return null;
		final double[] min = new double[] {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
		final double[] max = new double[] {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		for(final Branch br : branches.values())
		{
			for(int i = 0; i < br.xyz.length; i++)
			{
				final int d = i % 3;
				min[d] = Math.min( min[d], br.xyz[i] );
				max[d] = Math.max( max[d], br.xyz[i] );
			}
		}
		return new FinalRealInterval(min, max);
	}
}
