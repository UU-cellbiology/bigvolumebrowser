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

import java.awt.Point;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.imglib2.realtransform.AffineTransform3D;

import bvb.core.BigVolumeBrowser;
import bvb.shapes.BasicShape;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;

/**
 * Finds the skeleton branch and node a click lands on.
 * <p>
 * Works on the screen: the skeleton's nodes are projected to the canvas and the click is compared with 
 * each segment (and with the node spheres, when shown) in pixels. A click on the drawn tube, line or 
 * sphere is a hit; a click within {@link #getTolerance()} pixels of the centre line is a near hit, 
 * so thin lines are easy to click. Hits come before near hits, then the one closest to the viewer wins.
 * <p>
 * {@link #pickNearest(BigVolumeBrowser, Point)} instead finds the skeleton nearest to a point on the screen, 
 * however far: for "select the path nearest the cursor".
 * <p>
 * Only skeletons in BVB's shape list count (not transient ones), visible and shown at the current timepoint, 
 * and parts hidden by their clipping are skipped.
 */
public class SkeletonPicker
{
	private double tolerance = 5;
	
	/** how far from the centre line a click still counts (near hit), screen pixels. Default 5. **/
	public double getTolerance() { return tolerance; }
	
	public SkeletonPicker setTolerance(final double tolerance) { this.tolerance = Math.max( 0, tolerance ); return this; }
	
	/** picks the skeletons of BVB at a canvas point (pixels, as in a mouse event on the canvas); null if none is hit **/
	public SkeletonPick pick(final BigVolumeBrowser bvb, final Point canvasPoint)
	{
		if(canvasPoint == null)
			return null;
		return pick( skeletons( bvb ), canvasPoint.x, canvasPoint.y, new ViewerProjection( bvb ), bvb.bvvViewer.state().getCurrentTimepoint() );
	}
	
	/** picks among skeletons at a screen point, with a given projection (the core of picking, without a viewer) **/
	public SkeletonPick pick(final List< SkeletonShape > skeletons, final double x, final double y, final ScreenProjection projection, final int timePoint)
	{
		return pick( skeletons, x, y, projection, timePoint, new Best( FRONT_FIRST ), tolerance );
	}
	
	/** 
	 * the skeleton of BVB nearest to a canvas point on the screen, however far from it 
	 * (the tolerance does not apply); null if no skeleton is shown 
	 **/
	public SkeletonPick pickNearest(final BigVolumeBrowser bvb, final Point canvasPoint)
	{
		if(canvasPoint == null)
			return null;
		return pickNearest( skeletons( bvb ), canvasPoint.x, canvasPoint.y, new ViewerProjection( bvb ), bvb.bvvViewer.state().getCurrentTimepoint() );
	}
	
	/** 
	 * the skeleton nearest to a screen point: a click on a drawn tube, line or sphere first, then the smallest gap 
	 * between the point and the drawn outline, then the closest to the viewer 
	 **/
	public SkeletonPick pickNearest(final List< SkeletonShape > skeletons, final double x, final double y, final ScreenProjection projection, final int timePoint)
	{
		return pick( skeletons, x, y, projection, timePoint, new Best( NEAREST_FIRST ), Double.POSITIVE_INFINITY );
	}
	
	private SkeletonPick pick(final List< SkeletonShape > skeletons, final double x, final double y, final ScreenProjection projection, 
			final int timePoint, final Best best, final double limit)
	{
		for(final SkeletonShape shape : skeletons)
			if(isShown( shape, timePoint ))
				new ShapeOnScreen( shape, projection, x, y, limit ).pickInto( best );
		return best.pick;
	}
	
	private static List< SkeletonShape > skeletons(final BigVolumeBrowser bvb)
	{
		final List< SkeletonShape > skeletons = new ArrayList<>();
		for(final BasicShape sh : bvb.shapes)
			if(sh instanceof SkeletonShape)
				skeletons.add( ( SkeletonShape ) sh );
		return skeletons;
	}
	
	private static boolean isShown(final SkeletonShape shape, final int timePoint)
	{
		return shape.isVisible() && (shape.getTimePoint() < 0 || shape.getTimePoint() == timePoint);
	}
	
	/** hits before near hits, then closest to the viewer, then closest to the click **/
	private static final Comparator< SkeletonPick > FRONT_FIRST = Comparator.comparing( ( SkeletonPick p ) -> !p.onShape )
			.thenComparingDouble( p -> p.depth ).thenComparingDouble( p -> p.distance );
	
	/** hits before near hits, then the smallest gap to the drawn outline, then closest to the viewer **/
	private static final Comparator< SkeletonPick > NEAREST_FIRST = Comparator.comparing( ( SkeletonPick p ) -> !p.onShape )
			.thenComparingDouble( p -> p.gap ).thenComparingDouble( p -> p.depth );
	
	/** keeps the pick that comes first in an order (of equal ones, the one offered first) **/
	private static class Best
	{
		final Comparator< SkeletonPick > order;
		SkeletonPick pick;
		
		Best(final Comparator< SkeletonPick > order)
		{
			this.order = order;
		}
		
		void offer(final SkeletonPick p)
		{
			if(pick == null || order.compare( p, pick ) < 0)
				pick = p;
		}
	}
	
	/** one skeleton projected to the screen, tested against the click **/
	private class ShapeOnScreen
	{
		final SkeletonShape shape;
		final SkeletonData data;
		final ScreenProjection projection;
		final double cx, cy;
		final AffineTransform3D transform = new AffineTransform3D();
		final double transformScale;
		final SkeletonShape.DrawnRadii radii;
		final boolean lines, nodes;
		final double lineHalfWidth, nodeScale;
		final ClipRegion clip;
		
		/** how far from the centre line a point still counts, pixels **/
		final double limit;
		
		ShapeOnScreen(final SkeletonShape shape, final ScreenProjection projection, final double cx, final double cy, final double limit)
		{
			this.limit = limit;
			this.shape = shape;
			this.data = shape.getSkeletonData();
			this.projection = projection;
			this.cx = cx;
			this.cy = cy;
			shape.getTransform( transform );
			transformScale = meanScale( transform );
			radii = shape.getDrawnRadii();
			lines = shape.getSkeletonRenderMode() == SkeletonShape.RENDER_LINES;
			lineHalfWidth = Math.max( 0.5 * shape.getLineWidth(), 1.0 );
			nodes = shape.isNodesShown();
			nodeScale = shape.getNodeScale();
			final AffineTransform3D clipTransform = new AffineTransform3D();
			shape.getClipTransform( clipTransform );
			clip = new ClipRegion( shape.getClipState(), shape.getClipInterval(), clipTransform );
		}
		
		void pickInto(final Best best)
		{
			for(final SkeletonData.Branch br : data.branches())
			{
				final Projected p = project( br );
				for(int i = 1; i < br.size(); i++)
					testSegment( best, br, p, i - 1, i, i - 1, i, i - 1 );
				testJoinToParent( best, br, p );
				if(nodes || br.size() == 1)
					for(int i = 0; i < br.size(); i++)
						testNode( best, br, p, i );
			}
		}
		
		/** the segment from the parent's node to the branch's first node, drawn as part of the branch **/
		private void testJoinToParent(final Best best, final SkeletonData.Branch br, final Projected p)
		{
			if(br.getParentId() == SkeletonData.NO_PARENT)
				return;
			final SkeletonData.Branch parent = data.getBranch( br.getParentId() );
			if(parent == null || br.getParentNode() < 0 || br.getParentNode() >= parent.size())
				return;
			final Projected joined = new Projected( 2 );
			joined.set( 0, this, parent, br.getParentNode(), radii.radius( br, 0 ) );
			joined.copy( 1, p, 0 );
			testSegment( best, br, joined, 0, 1, 0, 0, -1 );
		}
		
		/** 
		 * a segment between projected points a and b; nodeA and nodeB are their node indices in the branch, 
		 * segment is reported in the pick (-1 for the join to the parent, which is not a segment of the branch) 
		 **/
		private void testSegment(final Best best, final SkeletonData.Branch br, final Projected p, final int a, final int b, 
				final int nodeA, final int nodeB, final int segment)
		{
			if(!p.visible[a] || !p.visible[b])
				return;
			final double abx = p.sx[b] - p.sx[a], aby = p.sy[b] - p.sy[a];
			final double len2 = abx * abx + aby * aby;
			double s = len2 == 0 ? 0 : ( ( cx - p.sx[a] ) * abx + ( cy - p.sy[a] ) * aby ) / len2;
			s = Math.min( Math.max( s, 0 ), 1 );
			final double distance = Math.hypot( cx - ( p.sx[a] + s * abx ), cy - ( p.sy[a] + s * aby ) );
			final double drawn = lines ? lineHalfWidth : lerp( p.radius[a], p.radius[b], s );
			if(distance > Math.max( drawn, limit ))
				return;
			final double [] world = new double[3];
			for(int d = 0; d < 3; d++)
				world[d] = lerp( p.world[a][d], p.world[b][d], s );
			offer( best, br, s < 0.5 ? nodeA : nodeB, segment, s, world, distance, drawn, lerp( p.depth[a], p.depth[b], s ) );
		}
		
		/** a node sphere (shown nodes, or a single-node branch such as a soma) **/
		private void testNode(final Best best, final SkeletonData.Branch br, final Projected p, final int i)
		{
			if(!p.visible[i])
				return;
			final double distance = Math.hypot( cx - p.sx[i], cy - p.sy[i] );
			final double drawn = p.radius[i] * (nodes ? nodeScale : 1.0);
			if(distance > Math.max( drawn, limit ))
				return;
			offer( best, br, i, -1, 0, p.world[i].clone(), distance, drawn, p.depth[i] );
		}
		
		private void offer(final Best best, final SkeletonData.Branch br, final int node, final int segment, final double fraction, 
				final double [] world, final double distance, final double drawn, final double depth)
		{
			if(clip.hidesWorld( world ))
				return;
			final SkeletonPick pick = new SkeletonPick();
			pick.shape = shape;
			pick.branchId = br.getId();
			pick.node = node;
			pick.segment = segment;
			pick.fraction = segment < 0 ? 0 : fraction;
			System.arraycopy( world, 0, pick.world, 0, 3 );
			pick.distance = distance;
			pick.gap = Math.max( 0, distance - drawn );
			pick.onShape = distance <= drawn;
			pick.depth = depth;
			best.offer( pick );
		}
		
		private Projected project(final SkeletonData.Branch br)
		{
			final Projected p = new Projected( br.size() );
			for(int i = 0; i < br.size(); i++)
				p.set( i, this, br, i, radii.radius( br, i ) );
			return p;
		}
	}
	
	/** nodes on the screen: world position, canvas position, depth and drawn radius in pixels **/
	private static class Projected
	{
		final double [][] world;
		final double [] sx, sy, depth, radius;
		final boolean [] visible;
		
		Projected(final int n)
		{
			world = new double[n][3];
			sx = new double[n];
			sy = new double[n];
			depth = new double[n];
			radius = new double[n];
			visible = new boolean[n];
		}
		
		void set(final int i, final ShapeOnScreen s, final SkeletonData.Branch br, final int node, final double shapeRadius)
		{
			s.transform.apply( new double[] { br.x( node ), br.y( node ), br.z( node ) }, world[i] );
			final double [] screen = new double[3];
			visible[i] = s.projection.project( world[i], screen );
			sx[i] = screen[0];
			sy[i] = screen[1];
			depth[i] = screen[2];
			radius[i] = shapeRadius * s.transformScale * s.projection.pixelsPerUnit( world[i] );
		}
		
		void copy(final int i, final Projected from, final int j)
		{
			world[i] = from.world[j];
			sx[i] = from.sx[j];
			sy[i] = from.sy[j];
			depth[i] = from.depth[j];
			radius[i] = from.radius[j];
			visible[i] = from.visible[j];
		}
	}
	
	/** average length of the transform's columns: how much it scales radii **/
	private static double meanScale(final AffineTransform3D t)
	{
		double sum = 0;
		for(int d = 0; d < 3; d++)
			sum += Math.sqrt( t.get( 0, d ) * t.get( 0, d ) + t.get( 1, d ) * t.get( 1, d ) + t.get( 2, d ) * t.get( 2, d ) );
		return sum / 3;
	}
	
	private static double lerp(final double a, final double b, final double s)
	{
		return a + s * ( b - a );
	}
}
