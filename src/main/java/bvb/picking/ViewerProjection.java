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

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.util.LinAlgHelpers;

import bvb.core.BVVSettings;
import bvb.core.BigVolumeBrowser;
import bvvpg.core.util.MatrixMath;

/** The projection of BVB's viewer as it is now (view transform, perspective or orthographic, canvas size). **/
public class ViewerProjection implements ScreenProjection
{
	private final Matrix4f worldToWindow;
	
	private final int [] viewport;
	
	private final int height;
	
	/** world direction of the canvas x axis, unit length **/
	private final double [] screenX = new double[3];
	
	private final Vector3f tmp = new Vector3f();

	public ViewerProjection(final BigVolumeBrowser bvb)
	{
		final AffineTransform3D view = new AffineTransform3D();
		bvb.bvvViewer.state().getViewerTransform( view );
		final int width = bvb.bvvViewer.getDisplay().getComponent().getWidth();
		height = bvb.bvvViewer.getDisplay().getComponent().getHeight();
		viewport = new int[] { 0, 0, width, height };
		worldToWindow = MatrixMath.screenPerspective( bvb.bvvViewer.getProjectionType(), BVVSettings.dCam, BVVSettings.dClipNear, BVVSettings.dClipFar, width, height, 0, new Matrix4f() )
				.mul( MatrixMath.affine( view, new Matrix4f() ) );
		final AffineTransform3D inverse = view.inverse();
		for(int d = 0; d < 3; d++)
			screenX[d] = inverse.get( d, 0 );
		LinAlgHelpers.normalize( screenX );
	}

	@Override
	public synchronized boolean project(final double [] world, final double [] screen)
	{
		worldToWindow.project( ( float ) world[0], ( float ) world[1], ( float ) world[2], viewport, tmp );
		screen[0] = tmp.x;
		screen[1] = height - tmp.y;
		screen[2] = tmp.z;
		return tmp.z >= 0 && tmp.z <= 1;
	}

	@Override
	public double pixelsPerUnit(final double [] world)
	{
		final double [] a = new double[3], b = new double[3], shifted = new double[3];
		LinAlgHelpers.add( world, screenX, shifted );
		project( world, a );
		project( shifted, b );
		return Math.hypot( b[0] - a[0], b[1] - a[1] );
	}
}
