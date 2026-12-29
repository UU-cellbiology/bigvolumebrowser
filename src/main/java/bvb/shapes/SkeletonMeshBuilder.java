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

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.imglib2.FinalRealInterval;
import net.imglib2.RealInterval;
import net.imglib2.mesh.impl.nio.BufferMesh;

import bvb.shapes.SkeletonData.Branch;

/** Builds a triangle mesh (tubes along branches, spheres at ends, junctions 
 * and single-node branches) from {@link SkeletonData}. CPU only, no GL calls,
 * so it can run on any thread. **/
final class SkeletonMeshBuilder
{
	/** result of the build **/
	static final class Geometry
	{
		/** tube mesh, or null for centre lines **/
		final BufferMesh mesh;
		
		/** centre lines: 6 floats (start and end xyz) per segment, or null for tubes **/
		final float[] lines;
		
		/** centre lines: one value per segment, tells which segments can be skipped when zoomed out, 
		 *  see {@link SkeletonMeshBuilder#lineStep(double, double)}; or null for tubes **/
		final float[] lineSteps;
		
		/** RGBA, 4 bytes per mesh vertex (or per segment end), or null if the skeleton has no colors **/
		final ByteBuffer colors;
		
		/** bounding box including radii **/
		final RealInterval bounds;
		
		/** true if some node colors are transparent **/
		final boolean bTransparentNodes;
		
		/** which vertices belong to which branch node, to recolor without a rebuild **/
		final ColorLayout layout;
		
		Geometry(final BufferMesh mesh, final float[] lines, final float[] lineSteps, final ByteBuffer colors, final RealInterval bounds, final boolean bTransparentNodes, final ColorLayout layout)
		{
			this.mesh = mesh;
			this.lines = lines;
			this.lineSteps = lineSteps;
			this.colors = colors;
			this.bounds = bounds;
			this.bTransparentNodes = bTransparentNodes;
			this.layout = layout;
		}
	}
	
	/** 
	 * Vertex order of a built mesh: for each run (branch) the tube rings, one per run node,
	 * then a sphere at the first and at the last run node (a single-node run has one sphere).
	 * Each run node points to the branch node that gives its color.
	 * For centre lines: two vertices (segment start and end) per segment, 
	 * one segment between consecutive run nodes (a single-node run has one zero-length segment).
	 */
	static final class ColorLayout
	{
		/** centre lines instead of tubes **/
		final boolean bLines;
		final int nSides;
		final int nSphereVerts;
		final int nVerts;
		/** branch id of each run **/
		final int[] runBranch;
		/** start of each run in src (length = runs + 1) **/
		final int[] runStart;
		/** branch node index of each run node **/
		final int[] src;
		
		ColorLayout(final boolean bLines, final int nSides, final int nSphereVerts, final int nVerts, final List<Run> runs)
		{
			this.bLines = bLines;
			this.nSides = nSides;
			this.nSphereVerts = nSphereVerts;
			this.nVerts = nVerts;
			runBranch = new int[runs.size()];
			runStart = new int[runs.size() + 1];
			int total = 0;
			for(int i = 0; i < runs.size(); i++)
			{
				runBranch[i] = runs.get( i ).branchId;
				runStart[i] = total;
				total += runs.get( i ).n;
			}
			runStart[runs.size()] = total;
			src = new int[total];
			for(int i = 0; i < runs.size(); i++)
			{
				System.arraycopy( runs.get( i ).src, 0, src, runStart[i], runs.get( i ).n );
			}
		}
	}
	
	/** vertex colors (RGBA bytes) and whether some are transparent **/
	static final class Colors
	{
		final ByteBuffer rgba;
		final boolean bTransparent;
		
		Colors(final ByteBuffer rgba, final boolean bTransparent)
		{
			this.rgba = rgba;
			this.bTransparent = bTransparent;
		}
	}
	
	/** 
	 * Vertex colors of a mesh built with the given layout, from the node colors of data
	 * (which must have the same branches and node counts as the data the mesh was built from).
	 * Returns null if the data has no colors.
	 */
	static Colors fillColors(final SkeletonData data, final ColorLayout layout, final int defaultARGB)
	{
		if(!data.hasColors())
			return null;
		final byte[] out = new byte[layout.nVerts * 4];
		boolean bTransparent = false;
		int v = 0;
		for(int r = 0; r < layout.runBranch.length; r++)
		{
			final Branch br = data.getBranch( layout.runBranch[r] );
			final int start = layout.runStart[r];
			final int n = layout.runStart[r + 1] - start;
			if(br == null)
				throw new IllegalArgumentException("Branch " + layout.runBranch[r] + " is missing, cannot recolor.");
			final int cFirst = br.argb( layout.src[start], defaultARGB );
			if(layout.bLines)
			{
				if(n == 1)
				{
					v = fill( out, v, 2, cFirst );
				}
				else
				{
					for(int i = 0; i < n - 1; i++)
					{
						v = fill( out, v, 1, br.argb( layout.src[start + i], defaultARGB ) );
						v = fill( out, v, 1, br.argb( layout.src[start + i + 1], defaultARGB ) );
					}
				}
			}
			else if(n == 1)
			{
				v = fill( out, v, layout.nSphereVerts, cFirst );
			}
			else
			{
				for(int i = 0; i < n; i++)
					v = fill( out, v, layout.nSides, br.argb( layout.src[start + i], defaultARGB ) );
				v = fill( out, v, layout.nSphereVerts, cFirst );
				v = fill( out, v, layout.nSphereVerts, br.argb( layout.src[start + n - 1], defaultARGB ) );
			}
		}
		if(v != layout.nVerts)
			throw new IllegalStateException("Color layout does not match the mesh.");
		for(int i = 3; i < out.length; i += 4)
		{
			if(( out[i] & 0xFF ) < BasicShape.TRANSPARENCY_THRESHOLD)
			{
				bTransparent = true;
				break;
			}
		}
		return new Colors( ByteBuffer.wrap( out ), bTransparent );
	}
	
	/** writes nVerts vertices of one color, returns the next vertex **/
	private static int fill(final byte[] out, final int v0, final int nVerts, final int argb)
	{
		final byte r = (byte) ( ( argb >> 16 ) & 0xFF );
		final byte g = (byte) ( ( argb >> 8 ) & 0xFF );
		final byte b = (byte) ( argb & 0xFF );
		final byte a = (byte) ( ( argb >>> 24 ) & 0xFF );
		for(int v = v0; v < v0 + nVerts; v++)
		{
			final int j = v * 4;
			out[j] = r;
			out[j + 1] = g;
			out[j + 2] = b;
			out[j + 3] = a;
		}
		return v0 + nVerts;
	}
	
	/** build parameters **/
	static final class Params
	{
		/** number of sides of tubes (and sphere slices) **/
		int nTubeSides = 8;
		
		/** all radii are multiplied by this **/
		double radiusScale = 1.0;
		
		/** if false, node radii are ignored and defaultRadius is used everywhere **/
		boolean bUseRadii = true;
		
		/** radius of nodes without a radius (0 or less). NaN means automatic. **/
		double defaultRadius = Double.NaN;
		
		/** color of branches without colors, when other branches have them **/
		int defaultARGB = 0xFFFFFFFF;
		
		/** centre lines instead of tubes **/
		boolean bLines = false;
		
		/** draw a sphere at each node **/
		boolean bNodes = false;
		
		/** node sphere radius = node radius times this **/
		double nodeScale = 1.5;
		
		Params copy()
		{
			final Params p = new Params();
			p.bNodes = bNodes;
			p.nodeScale = nodeScale;
			p.bLines = bLines;
			p.nTubeSides = nTubeSides;
			p.radiusScale = radiusScale;
			p.bUseRadii = bUseRadii;
			p.defaultRadius = defaultRadius;
			p.defaultARGB = defaultARGB;
			return p;
		}
	}
	
	/** preprocessed branch: positions and radii per node, and the branch node giving each node's color **/
	static final class Run
	{
		final int branchId;
		final double[] p;
		final double[] r;
		final int[] src;
		final int n;
		
		Run(final int branchId, final double[] p, final double[] r, final int[] src, final int n)
		{
			this.branchId = branchId;
			this.p = p;
			this.r = r;
			this.src = src;
			this.n = n;
		}
	}
	
	private SkeletonMeshBuilder() {}
	
	/** node spheres: centres, diameters and colors (RGBA 0..1) or null **/
	static final class Nodes
	{
		final float[] xyz;
		final float[] diameters;
		final float[] rgba;
		
		Nodes(final float[] xyz, final float[] diameters, final float[] rgba)
		{
			this.xyz = xyz;
			this.diameters = diameters;
			this.rgba = rgba;
		}
		
		int size()
		{
			return diameters.length;
		}
	}
	
	/** 
	 * One sphere per node of every branch, diameter = 2 * node radius * nodeScale.
	 * @param bColors use node colors (if the data has them), otherwise rgba is null
	 */
	static Nodes buildNodes(final SkeletonData data, final Params params, final boolean bColors)
	{
		final double defaultR = Double.isNaN( params.defaultRadius ) || params.defaultRadius <= 0 
				? autoRadius( data, params.bUseRadii ) : params.defaultRadius;
		final int n = data.numNodes();
		final float[] xyz = new float[n * 3];
		final float[] diam = new float[n];
		final boolean bRGBA = bColors && data.hasColors();
		final float[] rgba = bRGBA ? new float[n * 4] : null;
		int k = 0;
		for(final Branch br : data.branches())
		{
			for(int i = 0; i < br.size(); i++)
			{
				xyz[k * 3] = (float) br.x( i );
				xyz[k * 3 + 1] = (float) br.y( i );
				xyz[k * 3 + 2] = (float) br.z( i );
				diam[k] = (float) ( 2.0 * nodeRadius( br, i, params, defaultR ) * params.nodeScale );
				if(rgba != null)
				{
					final int argb = br.argb( i, params.defaultARGB );
					rgba[k * 4] = ( ( argb >> 16 ) & 0xFF ) / 255f;
					rgba[k * 4 + 1] = ( ( argb >> 8 ) & 0xFF ) / 255f;
					rgba[k * 4 + 2] = ( argb & 0xFF ) / 255f;
					rgba[k * 4 + 3] = ( ( argb >>> 24 ) & 0xFF ) / 255f;
				}
				k++;
			}
		}
		return new Nodes( xyz, diam, rgba );
	}
	
	static Geometry build(final SkeletonData data, final Params params)
	{
		if(params.bLines)
			return buildLines( data, params );
		return buildTubes( data, params );
	}
	
	/** step of segments that are never skipped (the first one of each branch) **/
	static final float ALWAYS_DRAWN = Float.MAX_VALUE;
	
	/** 
	 * Imagine marks along a branch, every 1, 2, 4, 8... (all powers of two, also 1/2, 1/4...) units of length. 
	 * Returns the widest spacing that has a mark within the segment.
	 * Drawing only the segments with this value of at least s then leaves gaps shorter than s, 
	 * for any power of two s, and segments drawn at a wide spacing are also drawn at all finer ones.
	 * @param start distance of the segment start from the branch start, along the branch
	 * @param end the same for the segment end
	 * @return 0 for a segment without length (it can be always skipped)
	 */
	static float lineStep(final double start, final double end)
	{
		if(!( end > start ))
			return 0f;
		//no mark is wider than the distance to the end, no need to go below the segment length
		double step = Math.scalb( 1.0, Math.getExponent( end ) );
		while(Math.floor( end / step ) <= Math.floor( start / step ))
		{
			step *= 0.5;
		}
		return (float) step;
	}
	
	/** 
	 * Centre lines: one segment between consecutive nodes of each branch 
	 * (the first one from the parent node), one zero-length segment for a single-node branch. 
	 */
	static Geometry buildLines(final SkeletonData data, final Params params)
	{
		final double defaultR = Double.isNaN( params.defaultRadius ) || params.defaultRadius <= 0 
				? autoRadius( data, params.bUseRadii ) : params.defaultRadius;
		final ArrayList<Run> runs = new ArrayList<>(data.numBranches());
		long nSegs = 0;
		for(final Branch br : data.branches())
		{
			final Run run = makeRun( data, br, params, defaultR );
			runs.add( run );
			nSegs += Math.max( 1, run.n - 1 );
		}
		if(nSegs * 6 > Integer.MAX_VALUE)
		{
			throw new IllegalArgumentException("Skeleton is too large (" + nSegs + " segments).");
		}
		final float[] lines = new float[(int)nSegs * 6];
		final float[] steps = new float[(int)nSegs];
		final double[] min = new double[] {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
		final double[] max = new double[] {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		int k = 0;
		for(final Run run : runs)
		{
			for(int i = 0; i < run.n; i++)
			{
				for(int d = 0; d < 3; d++)
				{
					min[d] = Math.min( min[d], run.p[i * 3 + d] );
					max[d] = Math.max( max[d], run.p[i * 3 + d] );
				}
			}
			if(run.n == 1)
			{
				for(int d = 0; d < 3; d++)
				{
					lines[k + d] = (float) run.p[d];
					lines[k + 3 + d] = (float) run.p[d];
				}
				steps[k / 6] = ALWAYS_DRAWN;
				k += 6;
			}
			else
			{
				//distance from the start, along the branch
				double length = 0;
				for(int i = 0; i < run.n - 1; i++)
				{
					double sq = 0;
					for(int d = 0; d < 3; d++)
					{
						lines[k + d] = (float) run.p[i * 3 + d];
						lines[k + 3 + d] = (float) run.p[( i + 1 ) * 3 + d];
						final double diff = run.p[( i + 1 ) * 3 + d] - run.p[i * 3 + d];
						sq += diff * diff;
					}
					final double next = length + Math.sqrt( sq );
					steps[k / 6] = i == 0 ? ALWAYS_DRAWN : lineStep( length, next );
					length = next;
					k += 6;
				}
			}
		}
		final RealInterval bounds = nSegs > 0 
				? new FinalRealInterval( min, max ) 
				: new FinalRealInterval( new double[3], new double[3] );
		final ColorLayout layout = new ColorLayout( true, 0, 0, (int)nSegs * 2, runs );
		final Colors colors = fillColors( data, layout, params.defaultARGB );
		return new Geometry(null, lines, steps, colors == null ? null : colors.rgba, bounds, colors != null && colors.bTransparent, layout);
	}
	
	static Geometry buildTubes(final SkeletonData data, final Params params)
	{
		final int nSides = Math.max( 3, params.nTubeSides );
		final int nStacks = Math.max( 2, nSides / 2 );
		final int nSphereVerts = ( nStacks + 1 ) * nSides;
		final int nSphereTris = nStacks * nSides * 2;
		
		final double defaultR = Double.isNaN( params.defaultRadius ) || params.defaultRadius <= 0 
				? autoRadius( data, params.bUseRadii ) : params.defaultRadius;

		//preprocess branches
		final ArrayList<Run> runs = new ArrayList<>(data.numBranches());
		for(final Branch br : data.branches())
		{
			runs.add( makeRun( data, br, params, defaultR ) );
		}
		
		//count vertices and triangles
		long nVerts = 0;
		long nTris = 0;
		for(final Run run : runs)
		{
			if(run.n == 1)
			{
				nVerts += nSphereVerts;
				nTris += nSphereTris;
			}
			else
			{
				nVerts += run.n * nSides + 2 * nSphereVerts;
				nTris += ( run.n - 1 ) * nSides * 2 + 2 * nSphereTris;
			}
		}
		if(nVerts * 3 > Integer.MAX_VALUE || nTris * 3 > Integer.MAX_VALUE)
		{
			throw new IllegalArgumentException("Skeleton is too large to build one mesh (" + nVerts + " vertices).");
		}
		final MeshArrays out = new MeshArrays((int)nVerts, (int)nTris);
		final double[] sphereUnit = unitSphere( nStacks, nSides );
		
		for(final Run run : runs)
		{
			if(run.n == 1)
			{
				addSphere( out, sphereUnit, nStacks, nSides, run, 0 );
			}
			else
			{
				addTube( out, run, nSides );
				addSphere( out, sphereUnit, nStacks, nSides, run, 0 );
				addSphere( out, sphereUnit, nStacks, nSides, run, run.n - 1 );
			}
		}
		
		final BufferMesh mesh = new BufferMesh( 
				FloatBuffer.wrap( out.verts ), 
				FloatBuffer.wrap( out.normals ), 
				FloatBuffer.wrap( new float[out.nV * 2] ), 
				IntBuffer.wrap( out.tris ), 
				FloatBuffer.wrap( new float[out.nT * 3] ));
		
		final RealInterval bounds = out.nV > 0 
				? new FinalRealInterval( out.min, out.max ) 
				: new FinalRealInterval( new double[3], new double[3] );
		final ColorLayout layout = new ColorLayout( false, nSides, nSphereVerts, out.nV, runs );
		final Colors colors = fillColors( data, layout, params.defaultARGB );
		return new Geometry(mesh, null, null, colors == null ? null : colors.rgba, bounds, colors != null && colors.bTransparent, layout);
	}
	
	private static Run makeRun(final SkeletonData data, final Branch br, final Params params, final double defaultR)
	{
		final int nNodes = br.size();
		boolean bPrepend = false;
		final double [] parentPos = new double [3];
		
		//connect to the parent node, if it is not the same point already
		if(br.getParentId() != SkeletonData.NO_PARENT)
		{
			final Branch parent = data.getBranch( br.getParentId() );
			if(parent != null && br.getParentNode() >= 0 && br.getParentNode() < parent.size())
			{
				final int pn = br.getParentNode();
				parentPos[0] = parent.x( pn );
				parentPos[1] = parent.y( pn );
				parentPos[2] = parent.z( pn );
				final double dx = parentPos[0] - br.x( 0 );
				final double dy = parentPos[1] - br.y( 0 );
				final double dz = parentPos[2] - br.z( 0 );
				final double eps = 1e-6 * nodeRadius( br, 0, params, defaultR );
				bPrepend = dx * dx + dy * dy + dz * dz > eps * eps;
			}
		}
		final int nMax = nNodes + (bPrepend ? 1 : 0);
		final double[] p = new double[nMax * 3];
		final double[] r = new double[nMax];
		final int[] src = new int[nMax];
		int n = 0;
		if(bPrepend)
		{
			p[0] = parentPos[0];
			p[1] = parentPos[1];
			p[2] = parentPos[2];
			r[0] = nodeRadius( br, 0, params, defaultR );
			src[0] = 0;
			n = 1;
		}
		for(int i = 0; i < nNodes; i++)
		{
			final double ri = nodeRadius( br, i, params, defaultR );
			//skip nodes at the same place as the previous one
			if(n > 0)
			{
				final double dx = br.x( i ) - p[(n - 1) * 3];
				final double dy = br.y( i ) - p[(n - 1) * 3 + 1];
				final double dz = br.z( i ) - p[(n - 1) * 3 + 2];
				final double eps = 1e-6 * ri;
				if(dx * dx + dy * dy + dz * dz <= eps * eps)
				{
					//keep the larger radius
					r[n - 1] = Math.max( r[n - 1], ri );
					continue;
				}
			}
			p[n * 3] = br.x( i );
			p[n * 3 + 1] = br.y( i );
			p[n * 3 + 2] = br.z( i );
			r[n] = ri;
			src[n] = i;
			n++;
		}
		return new Run(br.getId(), p, r, src, n);
	}
	
	/** the radius used where nodes have none: the shape's default, or an automatic one **/
	static double defaultRadius(final SkeletonData data, final Params params)
	{
		return Double.isNaN( params.defaultRadius ) || params.defaultRadius <= 0 
				? autoRadius( data, params.bUseRadii ) : params.defaultRadius;
	}
	
	static double nodeRadius(final Branch br, final int i, final Params params, final double defaultR)
	{
		final double ri = br.radius( i );
		if(params.bUseRadii && ri > 0 && Double.isFinite( ri ))
			return ri * params.radiusScale;
		return defaultR * params.radiusScale;
	}
	
	/** median of positive radii, or half of the median node spacing, or 1 **/
	static double autoRadius(final SkeletonData data, final boolean bUseRadii)
	{
		final int nMaxSamples = 10000;
		final int nStep = Math.max( 1, data.numNodes() / nMaxSamples );
		final double[] samples = new double[Math.min( data.numNodes(), nMaxSamples + data.numBranches() ) + 1];
		int nS = 0;
		int count = 0;
		if(bUseRadii)
		{
			for(final Branch br : data.branches())
			{
				for(int i = 0; i < br.size(); i++, count++)
				{
					if(count % nStep != 0 || nS >= samples.length)
						continue;
					final double ri = br.radius( i );
					if(ri > 0 && Double.isFinite( ri ))
					{
						samples[nS++] = ri;
					}
				}
			}
			if(nS > 0)
			{
				return median(samples, nS);
			}
		}
		count = 0;
		for(final Branch br : data.branches())
		{
			for(int i = 1; i < br.size(); i++, count++)
			{
				if(count % nStep != 0 || nS >= samples.length)
					continue;
				final double dx = br.x( i ) - br.x( i - 1 );
				final double dy = br.y( i ) - br.y( i - 1 );
				final double dz = br.z( i ) - br.z( i - 1 );
				final double d = Math.sqrt( dx * dx + dy * dy + dz * dz );
				if(d > 0)
				{
					samples[nS++] = d;
				}
			}
		}
		if(nS > 0)
		{
			return 0.5 * median(samples, nS);
		}
		return 1.0;
	}
	
	private static double median(final double[] values, final int n)
	{
		final double[] v = Arrays.copyOf( values, n );
		Arrays.sort( v );
		return v[n / 2];
	}
	
	/** unit sphere positions (= normals), (nStacks+1) x nSides **/
	private static double[] unitSphere(final int nStacks, final int nSides)
	{
		final double[] s = new double[( nStacks + 1 ) * nSides * 3];
		int k = 0;
		for(int i = 0; i <= nStacks; i++)
		{
			final double phi = Math.PI * i / nStacks;
			final double sp = Math.sin( phi );
			final double cp = Math.cos( phi );
			for(int j = 0; j < nSides; j++)
			{
				final double theta = 2.0 * Math.PI * j / nSides;
				s[k++] = sp * Math.cos( theta );
				s[k++] = sp * Math.sin( theta );
				s[k++] = cp;
			}
		}
		return s;
	}
	
	private static void addSphere(final MeshArrays out, final double[] unit, final int nStacks, final int nSides, final Run run, final int node)
	{
		final int v0 = out.nV;
		final double cx = run.p[node * 3];
		final double cy = run.p[node * 3 + 1];
		final double cz = run.p[node * 3 + 2];
		final double rad = run.r[node];
		for(int k = 0; k < unit.length; k += 3)
		{
			out.addVertex( cx + rad * unit[k], cy + rad * unit[k + 1], cz + rad * unit[k + 2], 
					unit[k], unit[k + 1], unit[k + 2] );
		}
		for(int i = 0; i < nStacks; i++)
		{
			for(int j = 0; j < nSides; j++)
			{
				final int jn = ( j + 1 ) % nSides;
				final int a = v0 + i * nSides + j;
				final int b = v0 + i * nSides + jn;
				final int c = v0 + ( i + 1 ) * nSides + j;
				final int d = v0 + ( i + 1 ) * nSides + jn;
				out.addTriangle( a, c, b );
				out.addTriangle( b, c, d );
			}
		}
	}
	
	/** tube along the run using rotation-minimizing frames (double reflection, Wang et al. 2008) **/
	private static void addTube(final MeshArrays out, final Run run, final int nSides)
	{
		final int n = run.n;
		final double[] p = run.p;
		
		//tangents
		final double[] t = new double[n * 3];
		for(int i = 0; i < n; i++)
		{
			final double[] tan = new double[3];
			if(i == 0)
			{
				diff( p, 1, 0, tan );
				normalize( tan );
			}
			else if(i == n - 1)
			{
				diff( p, n - 1, n - 2, tan );
				normalize( tan );
			}
			else
			{
				final double[] a = new double[3];
				final double[] b = new double[3];
				diff( p, i + 1, i, a );
				diff( p, i, i - 1, b );
				normalize( a );
				normalize( b );
				for(int d = 0; d < 3; d++)
					tan[d] = a[d] + b[d];
				//sharp U-turn, use the outgoing direction
				if(!normalize( tan ))
				{
					System.arraycopy( a, 0, tan, 0, 3 );
				}
			}
			System.arraycopy( tan, 0, t, i * 3, 3 );
		}
		
		//initial normal, perpendicular to the first tangent
		final double[] rCur = new double[3];
		if(Math.abs( t[0] ) < 0.9)
			rCur[0] = 1.0;
		else
			rCur[1] = 1.0;
		final double dot0 = dot( rCur, 0, t, 0 );
		for(int d = 0; d < 3; d++)
			rCur[d] -= dot0 * t[d];
		normalize( rCur );
		
		final double[] s = new double[3];
		final double[] v1 = new double[3];
		final double[] rL = new double[3];
		final double[] tL = new double[3];
		final double[] v2 = new double[3];
		final double[] cosT = new double[nSides];
		final double[] sinT = new double[nSides];
		for(int k = 0; k < nSides; k++)
		{
			cosT[k] = Math.cos( 2.0 * Math.PI * k / nSides );
			sinT[k] = Math.sin( 2.0 * Math.PI * k / nSides );
		}
		
		final int v0 = out.nV;
		for(int i = 0; i < n; i++)
		{
			if(i > 0)
			{
				//propagate the frame from i-1 to i
				diff( p, i, i - 1, v1 );
				final double c1 = dot( v1, 0, v1, 0 );
				if(c1 > 0)
				{
					final double kr = 2.0 / c1 * dot( v1, 0, rCur, 0 );
					final double kt = 2.0 / c1 * dot( v1, 0, t, ( i - 1 ) * 3 );
					for(int d = 0; d < 3; d++)
					{
						rL[d] = rCur[d] - kr * v1[d];
						tL[d] = t[( i - 1 ) * 3 + d] - kt * v1[d];
					}
					for(int d = 0; d < 3; d++)
						v2[d] = t[i * 3 + d] - tL[d];
					final double c2 = dot( v2, 0, v2, 0 );
					final double k2 = c2 > 1e-20 ? 2.0 / c2 * dot( v2, 0, rL, 0 ) : 0.0;
					for(int d = 0; d < 3; d++)
						rCur[d] = rL[d] - k2 * v2[d];
				}
				//keep it orthonormal against rounding errors
				final double dt = dot( rCur, 0, t, i * 3 );
				for(int d = 0; d < 3; d++)
					rCur[d] -= dt * t[i * 3 + d];
				normalize( rCur );
			}
			//s = t x r
			s[0] = t[i * 3 + 1] * rCur[2] - t[i * 3 + 2] * rCur[1];
			s[1] = t[i * 3 + 2] * rCur[0] - t[i * 3] * rCur[2];
			s[2] = t[i * 3] * rCur[1] - t[i * 3 + 1] * rCur[0];
			
			final double rad = run.r[i];
			for(int k = 0; k < nSides; k++)
			{
				final double nx = cosT[k] * rCur[0] + sinT[k] * s[0];
				final double ny = cosT[k] * rCur[1] + sinT[k] * s[1];
				final double nz = cosT[k] * rCur[2] + sinT[k] * s[2];
				out.addVertex( p[i * 3] + rad * nx, p[i * 3 + 1] + rad * ny, p[i * 3 + 2] + rad * nz, 
						nx, ny, nz );
			}
		}
		for(int i = 0; i < n - 1; i++)
		{
			for(int k = 0; k < nSides; k++)
			{
				final int kn = ( k + 1 ) % nSides;
				final int a = v0 + i * nSides + k;
				final int b = v0 + i * nSides + kn;
				final int c = v0 + ( i + 1 ) * nSides + k;
				final int d = v0 + ( i + 1 ) * nSides + kn;
				out.addTriangle( a, b, c );
				out.addTriangle( b, d, c );
			}
		}
	}
	
	private static void diff(final double[] p, final int i, final int j, final double[] out)
	{
		for(int d = 0; d < 3; d++)
			out[d] = p[i * 3 + d] - p[j * 3 + d];
	}
	
	private static double dot(final double[] a, final int ia, final double[] b, final int ib)
	{
		return a[ia] * b[ib] + a[ia + 1] * b[ib + 1] + a[ia + 2] * b[ib + 2];
	}
	
	/** normalizes in place, returns false if the vector is (almost) zero **/
	private static boolean normalize(final double[] v)
	{
		final double len = Math.sqrt( v[0] * v[0] + v[1] * v[1] + v[2] * v[2] );
		if(len < 1e-30)
			return false;
		v[0] /= len;
		v[1] /= len;
		v[2] /= len;
		return true;
	}
	
	/** growing output, sizes known in advance **/
	private static final class MeshArrays
	{
		final float[] verts;
		final float[] normals;
		final int[] tris;
		int nV = 0;
		int nT = 0;
		final double[] min = new double[] {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
		final double[] max = new double[] {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		
		MeshArrays(final int nVerts, final int nTris)
		{
			verts = new float[nVerts * 3];
			normals = new float[nVerts * 3];
			tris = new int[nTris * 3];
		}
		
		void addVertex(final double x, final double y, final double z, 
				final double nx, final double ny, final double nz)
		{
			final int i = nV * 3;
			verts[i] = (float) x;
			verts[i + 1] = (float) y;
			verts[i + 2] = (float) z;
			normals[i] = (float) nx;
			normals[i + 1] = (float) ny;
			normals[i + 2] = (float) nz;
			min[0] = Math.min( min[0], x );
			min[1] = Math.min( min[1], y );
			min[2] = Math.min( min[2], z );
			max[0] = Math.max( max[0], x );
			max[1] = Math.max( max[1], y );
			max[2] = Math.max( max[2], z );
			nV++;
		}
		
		void addTriangle(final int a, final int b, final int c)
		{
			final int i = nT * 3;
			tris[i] = a;
			tris[i + 1] = b;
			tris[i + 2] = c;
			nT++;
		}
	}
}
