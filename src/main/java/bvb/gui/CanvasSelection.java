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
package bvb.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.imglib2.FinalRealInterval;
import net.imglib2.RealPoint;
import net.imglib2.realtransform.AffineTransform3D;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import bvb.core.BVVSettings;
import bvb.core.BigVolumeBrowser;
import bvb.geometry.Cuboid3D;
import bvb.geometry.Intersections3D;
import bvb.geometry.Line3D;
import bvb.shapes.BasicShape;
import bvvpg.core.util.MatrixMath;

public class CanvasSelection
{

	public static Object findClosestObjectOnCanvasOnClick(final BigVolumeBrowser bvb, boolean bShouldNotBeSelected)
	{	
		double minZ = Double.POSITIVE_INFINITY; 
		
		Object closestObject = null;
		
		final Line3D clickRay =  findClickRay(bvb, true);
		if(clickRay == null)
			return null;
		
		final AffineTransform3D viewTransform = new AffineTransform3D();
		bvb.bvvViewer.state().getViewerTransform(viewTransform);
		final List<SourceAndConverter<?>> selectedSAC = bvb.selectedObjects.getSelectedSources();
		final List<BasicShape> selectedShapes = bvb.selectedObjects.getSelectedShapes();
		//sources
		final Set< SourceAndConverter< ? > > visibleSet = bvb.bvvViewer.state().getVisibleSources();
		final int nTimePoint = bvb.bvvViewer.state().getCurrentTimepoint();
		for(final SourceAndConverter< ? > sac :visibleSet)
		{
			if(bShouldNotBeSelected && selectedSAC.contains( sac ))
			{
				continue;
			}
			final Source< ? > src = sac.getSpimSource();
			if(src.isPresent( nTimePoint ))
			{
				final double [] min = src.getSource( nTimePoint, 0 ).minAsDoubleArray();
				final double [] max = src.getSource( nTimePoint, 0 ).maxAsDoubleArray();
				//extend to include all range
				for(int d=0; d<3; d++)
				{
					min[d] -= 0.5;
					max[d] += 0.5;
				}
				final FinalRealInterval interval = new FinalRealInterval(min, max);
				final AffineTransform3D srcTransform = new AffineTransform3D();
				src.getSourceTransform( nTimePoint, 0, srcTransform );
				Cuboid3D objectCube = new Cuboid3D(interval);
				objectCube.applyTransform( srcTransform );
				objectCube.applyTransform( viewTransform );
				final ArrayList< RealPoint > intersectionPoints = Intersections3D.cuboidLinesIntersect(objectCube, clickRay);
				if(intersectionPoints.size() > 0)
				{
					for(final RealPoint rp:intersectionPoints)
					{
						if(rp.getDoublePosition( 2 ) < minZ)
						{
							minZ = rp.getDoublePosition( 2 );
							closestObject = sac;
						}
					}
				}
			}
		}
		
		
		for(final BasicShape sh : bvb.shapes)
		{
			if(bShouldNotBeSelected && selectedShapes.contains( sh ))
			{
				continue;
			}

			if(sh.isVisible())
			{				
				Cuboid3D objectCube = new Cuboid3D(sh.boundingBoxNotTransformed());
				final AffineTransform3D shTransform = new AffineTransform3D();
				sh.getTransform( shTransform );				
				objectCube.applyTransform( shTransform );
				objectCube.applyTransform( viewTransform );
				final ArrayList< RealPoint > intersectionPoints = Intersections3D.cuboidLinesIntersect(objectCube, clickRay);
				if(intersectionPoints.size() > 0)
				{
					for(final RealPoint rp:intersectionPoints)
					{
						if(rp.getDoublePosition( 2 ) < minZ)
						{
							minZ = rp.getDoublePosition( 2 );
							closestObject = sh;
						}
					}
				}

			}
		}
		
		return closestObject;

	}
	/** returns a click line through the frustum,
	 * in the world system of  coordinates.
	 * If withViewerTransform is true, applies ViewerTransform **/
	public static Line3D findClickRay(final BigVolumeBrowser bvb, boolean withViewerTransform)
	{
		return findClickRay(bvb, bvb.bvvViewer.getDisplay().getComponent().getMousePosition(), withViewerTransform);
	}
	
	/** returns a line through the frustum at a point of the viewer canvas (pixels, as in a mouse event on {@code bvvViewer.getDisplay().getComponent()}),
	 * in the world system of coordinates; if withViewerTransform is true, in the viewer (camera) system instead. 
	 * Null if point_mouse is null. **/
	public static Line3D findClickRay(final BigVolumeBrowser bvb, final java.awt.Point point_mouse, boolean withViewerTransform)
	{
		final double [][] ends = findClickRayEnds(bvb, point_mouse, withViewerTransform);
		if(ends == null)
			return null;
		return new Line3D(new RealPoint(ends[0]), new RealPoint(ends[1]));
	}
	
	/** the two ends of the click ray at a point of the viewer canvas (pixels, as in a mouse event on it):
	 * [0] on the near clipping plane, [1] on the far one, in the world system of coordinates;
	 * if withViewerTransform is true, in the viewer (camera) system instead. Null if point_mouse is null. **/
	public static double[][] findClickRayEnds(final BigVolumeBrowser bvb, final java.awt.Point point_mouse, boolean withViewerTransform)
	{
		if(point_mouse == null)
		{
			return null;
		}
		//get perspective matrix:
		final AffineTransform3D viewTransform = new AffineTransform3D();
		bvb.bvvViewer.state().getViewerTransform(viewTransform);
		// the canvas, not the whole viewer panel (which also holds the time slider)
		final int sW = bvb.bvvViewer.getDisplay().getComponent().getWidth();
		final int sH = bvb.bvvViewer.getDisplay().getComponent().getHeight();
		Matrix4f matPerspWorld = new Matrix4f();
		MatrixMath.screenPerspective(bvb.bvvViewer.getProjectionType(), BVVSettings.dCam, BVVSettings.dClipNear, BVVSettings.dClipFar, sW, sH, 0, matPerspWorld ).mul( MatrixMath.affine( viewTransform, new Matrix4f() ) );
		
		Vector3f temp = new Vector3f(); 
		
		final double [][] ends = new double[2][3];
		for (int z =0 ; z<2; z++)
		{
			//z=1 ->far from camera z=0 -> close to camera
			matPerspWorld.unproject(point_mouse.x,sH-(float)point_mouse.y,z, new int[] { 0, 0, sW, sH },temp);
			ends[z][0] = temp.x;
			ends[z][1] = temp.y;
			ends[z][2] = temp.z;
			if(withViewerTransform)
			{
				viewTransform.apply( ends[z], ends[z] );
			}
		}
		return ends;
	}
}
