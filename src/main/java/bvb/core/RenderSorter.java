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
package bvb.core;

import static com.jogamp.opengl.GL.GL_DEPTH_TEST;
import static com.jogamp.opengl.GL.GL_RGBA8;

import com.jogamp.opengl.GL;
import com.jogamp.opengl.GL3;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import bvb.shapes.BasicMeshShape;
import bvb.shapes.BasicShape;
import bvb.shapes.BasicShape.AlphaType;
import bvb.shapes.BasicSpots;
import bvb.shapes.SkeletonShape;
import bvvpg.core.offscreen.FlexibleFBO;
import bvvpg.core.offscreen.OffScreenFrameBufferWithDepth;
import bvvpg.core.render.RenderData;
import bvvpg.core.util.MatrixMath;


public class RenderSorter
{
	final BigVolumeBrowser bvb;

	final ArrayList<BasicShape> shOpaque = new ArrayList<>();
	final ArrayList<BasicShape> shTransparent = new ArrayList<>();
	
	final ArrayList<BasicShape> shOpaqueMSAA = new ArrayList<>();
	final ArrayList<BasicShape> shOpaqueRegular = new ArrayList<>();
	final ArrayList<BasicShape> shOpaqueEDL = new ArrayList<>();
	final ArrayList<BasicShape> shOpaqueLines = new ArrayList<>();
	final ArrayList<BasicShape> shTransparentMSAA = new ArrayList<>();
	final ArrayList<BasicShape> shTransparentRegular = new ArrayList<>();
	
	FlexibleFBO flexibleFBO;
	
	int [] screen_size;
	Matrix4f pvm;
	Matrix4f view;
	Matrix4f vm; 
	int nTimePoint;
	
	public RenderSorter(final BigVolumeBrowser bvb_) 
	{
		bvb = bvb_;
	}
	
	public void initBuffer()
	{
		flexibleFBO = new FlexibleFBO(BVVSettings.renderWidth, BVVSettings.renderHeight, GL_RGBA8, false); 
	}
	
	void initDrawState(final GL3 gl, final RenderData data)
	{
		//clear buffer with color
		gl.glClear(GL.GL_COLOR_BUFFER_BIT);
		gl.glDepthFunc(GL.GL_LESS);
		gl.glEnable(GL.GL_BLEND);
		gl.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA);
		
		//get viewport size and transform matrices 
		screen_size = new int [] {(int)data.getScreenWidth(), (int) data.getScreenHeight()};
		pvm = new Matrix4f( data.getPv() );
		view = MatrixMath.affine( data.getRenderTransformWorldToScreen(), new Matrix4f() );
		vm = MatrixMath.screen( data.getDCam(), screen_size[0], screen_size[1], new Matrix4f() ).mul( view );
		
		nTimePoint = bvb.bvvViewer.state().getCurrentTimepoint();
	}
	
	public void drawOpaque(final GL3 gl, final RenderData data)
	{
		initDrawState(gl, data);
		sort();
		if(!shOpaqueRegular.isEmpty())
		{
			for(final BasicShape sh : shOpaqueRegular)
			{
				sh.draw( gl, pvm, vm, screen_size, nTimePoint, AlphaType.OPAQUE );
			}
		}
		if(!shOpaqueMSAA.isEmpty())
		{
			flexibleFBO.setMSAAEnabled( true );
			flexibleFBO.bind( gl );

			for(final BasicShape sh : shOpaqueMSAA)
			{
				sh.draw( gl, pvm, vm, screen_size, nTimePoint, AlphaType.OPAQUE );
			}			
			flexibleFBO.unbind( gl, false );
			flexibleFBO.drawQuadColorDepth( gl );
		}
		
		if(!shOpaqueEDL.isEmpty())
		{
			flexibleFBO.setMSAAEnabled( BVBSettings.bMultiSampleSpots );
			flexibleFBO.bind( gl );

			for(final BasicShape sh : shOpaqueEDL)
			{
				sh.draw( gl, pvm, vm, screen_size, nTimePoint, AlphaType.OPAQUE );
			}			
			flexibleFBO.unbind( gl, false );
			flexibleFBO.drawQuadEDL( gl, BVVSettings.fnratio, BVBSettings.fEDLRadius, BVBSettings.fEDLStrength );
		}
		
		//lines go last, so their smooth edges blend with the shapes behind them
		for(final BasicShape sh : shOpaqueLines)
		{
			sh.draw( gl, pvm, vm, screen_size, nTimePoint, AlphaType.OPAQUE );
		}
	}
	
	public void drawTransparent(final GL3 gl, final OffScreenFrameBufferWithDepth sceneVolBuffer)
	{
		flexibleFBO.setMSAAEnabled( false );	
		drawTransparentShapes(gl, sceneVolBuffer, shTransparentRegular, true, false );
		
		if(!shTransparentMSAA.isEmpty())
		{
			flexibleFBO.setMSAAEnabled( true );	
			drawTransparentShapes(gl, sceneVolBuffer, shTransparentMSAA, false, true );
		}
	}
	
	void drawTransparentShapes(final GL3 gl, 
			 				   final OffScreenFrameBufferWithDepth sceneVolBuffer, 
			 				   final List<BasicShape> shapes,
			 				   final boolean bDrawBoxes, final boolean bindMSAA)
	{
		gl.glDepthMask(true);
		if( BVBSettings.transparentAlpha == AlphaType.OIT )
		{
			flexibleFBO.bind( gl );
			sceneVolBuffer.drawQuadDepth( gl, true );
			gl.glBlendFunc( GL.GL_ONE, GL.GL_ONE ); // Additive RGB + alpha
			gl.glBlendEquation( GL.GL_FUNC_ADD );
		}
		else if (bindMSAA)
		{
			flexibleFBO.bind( gl );
			gl.glDepthFunc(GL.GL_ALWAYS);
			sceneVolBuffer.drawQuadColorDepth( gl, true );
			gl.glDepthFunc(GL.GL_LESS);
			gl.glDisable( GL.GL_SAMPLE_ALPHA_TO_COVERAGE );
	        gl.glBlendFunc( GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA );
		}
		
		//disable depth writing
		gl.glDepthMask(false);
		
		//draw boxes to regular buffer
		if(bDrawBoxes)
		{
			bvb.volumeBoxes.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.transparentAlpha );
			//draw clip boxes
			bvb.clipBoxes.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.transparentAlpha );
		}
		
		final int shapeN = shapes.size();
		
		for(int i = 0; i < shapeN; i++)
		{
			final BasicShape sh = shapes.get( i );			
			sh.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.transparentAlpha );
		}

		gl.glDepthMask(true);
		gl.glDisable( GL_DEPTH_TEST );	
		
		if(BVBSettings.transparentAlpha == AlphaType.OIT)
		{
			flexibleFBO.unbind( gl, false );
			gl.glBlendFunc( GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA );
			flexibleFBO.drawQuadAlpha( gl );

		}else if (bindMSAA)
		{
			flexibleFBO.unbind( gl, false );
	        gl.glDisable( GL.GL_BLEND );
	        //mmm, depth is lost, but should be ok, it is the last drawing call
			flexibleFBO.drawQuad( gl );
			gl.glEnable( GL.GL_BLEND );
			gl.glBlendFunc( GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA );
		}
		gl.glEnable( GL_DEPTH_TEST );
	}
	
	/** 
	 * Draws shapes on top of everything drawn so far (they are only depth tested against each other).
	 * Called last, into the final frame buffer.
	 */
	public void drawOnTop(final GL3 gl, final List<? extends BasicShape> shapes)
	{
		if(shapes.isEmpty())
			return;
		gl.glDepthMask( true );
		gl.glClear( GL.GL_DEPTH_BUFFER_BIT );
		gl.glEnable( GL.GL_DEPTH_TEST );
		gl.glDepthFunc( GL.GL_LESS );
		gl.glEnable( GL.GL_BLEND );
		gl.glBlendFunc( GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA );
		for(final BasicShape sh : shapes)
		{
			if(sh.isVisible())
			{
				sh.draw( gl, pvm, vm, screen_size, nTimePoint, sh.isTransparent() ? AlphaType.ALPHA_OVER : AlphaType.OPAQUE );
			}
		}
	}
	
	/** centre lines smooth their own edges, so they do not need (slow) multisampling **/
	static boolean isLinesOnly(final BasicShape sh)
	{
		return sh instanceof SkeletonShape && ( ( SkeletonShape ) sh ).isLinesOnly();
	}
	
	public void sort()
	{
		// shapes can be added or removed from other threads,
		// so iterate over a snapshot
		final List< BasicShape > shapes;
		synchronized(bvb.shapes)
		{
			shapes = new ArrayList<>( bvb.shapes );
		}

		shOpaque.clear();
		shTransparent.clear();
		shOpaqueMSAA.clear();
		shOpaqueRegular.clear();
		shOpaqueEDL.clear();
		shOpaqueLines.clear();
		shTransparentMSAA.clear();
		shTransparentRegular.clear();
		
		final int shapeN = shapes.size();
		
		for(int i = 0; i < shapeN; i++)
		{
			final BasicShape sh = shapes.get( i );	
			if(sh.isVisible())
			{
				if(!sh.isTransparent())
				{
					shOpaque.add( sh );
				}
				else
				{
					shTransparent.add( sh );
				}
			}
		}

		for(int i = 0; i < shOpaque.size(); i++)
		{
			final BasicShape sh = shOpaque.get( i );	
			//first find spots with EDL
			boolean isEDL = false;
			if(sh instanceof BasicSpots)
			{
				final BasicSpots spots = ( BasicSpots ) sh;
				if(spots.getPointShade() == 2 && spots.getRenderType() < 2)
				{
					isEDL = true;
					shOpaqueEDL.add( sh );
				}					
			}
			//the rest of shapes
			if(!isEDL)
			{
				if(isLinesOnly( sh ))
				{
					shOpaqueLines.add( sh );
				}
				else if(sh instanceof BasicMeshShape )
				{
					if(BVBSettings.bMultiSampleMesh)
					{
						shOpaqueMSAA.add( sh );
					}
					else
					{
						shOpaqueRegular.add( sh );
					}
				}
				if(sh instanceof BasicSpots )
				{
					if(BVBSettings.bMultiSampleSpots)
					{
						shOpaqueMSAA.add( sh );
					}
					else
					{
						shOpaqueRegular.add( sh );
					}
				}
			}
		}
		
		for(int i = 0; i < shTransparent.size(); i++)
		{
			final BasicShape sh = shTransparent.get( i );	
			if(sh instanceof BasicMeshShape )
			{
				if(BVBSettings.bMultiSampleMesh && !isLinesOnly( sh ))
				{
					shTransparentMSAA.add( sh );
				}
				else
				{
					shTransparentRegular.add( sh );
				}
			}
			if(sh instanceof BasicSpots )
			{
				if(BVBSettings.bMultiSampleSpots)
				{
					shTransparentMSAA.add( sh );
				}
				else
				{
					shTransparentRegular.add( sh );
				}
			}
		}
	}
	
}
