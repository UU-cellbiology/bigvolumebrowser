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
package bvb.scene;

import static com.jogamp.opengl.GL.GL_FLOAT;
import static com.jogamp.opengl.GL.GL_UNSIGNED_BYTE;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector4f;

import com.jogamp.opengl.GL;
import com.jogamp.opengl.GL3;

import bvb.core.BVBSettings;
import bvb.core.BVVSettings;
import bvb.shapes.BasicShape.AlphaType;
import bvvpg.core.backend.jogl.JoglGpuContext;
import bvvpg.core.shadergen.DefaultShader;
import bvvpg.core.shadergen.Shader;
import bvvpg.core.shadergen.generate.Segment;
import bvvpg.core.shadergen.generate.SegmentTemplate;
import bvvpg.core.util.MatrixMath;
import net.imglib2.realtransform.AffineTransform3D;

/**
 * Centre lines of a skeleton, all segments in one buffer and one (instanced) draw call.
 * Each segment becomes a screen-facing quad of a fixed width in pixels, 
 * with round antialiased ends (so joins between segments are round too). 
 * Where nodes are closer than a pixel or so on the screen, only some of the segments are drawn,
 * enough of them to leave no gaps.
 * Supports per-segment-end colors, clipping, the shape transform and weighted OIT.
 * Data can be set from any thread; GPU work happens in draw (rendering thread).
 */
public class VisSkeletonLines extends AbstractClipTransformVis
{
	private Shader prog;
	
	private int vao;
	
	/** 0 = segment ends (xyz xyz), 1 = colors (RGBA RGBA), 2 = steps **/
	private final int[] gpuBuffers = new int[3];
	
	private boolean bBuffersGenerated = false;
	
	/** segments uploaded to the GPU **/
	private boolean initialized = false;
	
	/** 6 floats per segment **/
	private volatile float[] segments = null;
	
	/** 1 float per segment **/
	private volatile float[] steps = null;
	
	/** 8 bytes per segment, or null **/
	private volatile ByteBuffer colors = null;
	
	/** number of segments on the GPU **/
	private int nSegmentsGPU = 0;
	
	/** colors uploaded with the segments **/
	private boolean bColorsGPU = false;
	
	private Vector4f l_color = new Vector4f(Color.WHITE.getComponents(null));
	
	private boolean bUseColors = true;
	
	/** line width in pixels **/
	private float fLineWidth = 2.0f;
	
	private final float fAntiAlias = 1.0f;
	
	/** Longest gap allowed between the segments that are drawn, as a part of the line width. 
	 *  Their ends are round, so gaps this short are covered. **/
	private static final float MAX_GAP = 0.5f;
	
	public VisSkeletonLines()
	{
		initShader();
	}
	
	private void initShader()
	{
		final Segment lineVp = new SegmentTemplate( VisSkeletonLines.class, BVBSettings.sShaderPath + "skeleton/lines.vp" ).instantiate();
		final Segment lineFp = new SegmentTemplate( VisSkeletonLines.class, BVBSettings.sShaderPath + "skeleton/lines.fp" ).instantiate();
		prog = new DefaultShader( lineVp.getCode(), lineFp.getCode() );
	}
	
	/** 
	 * @param segments_ 6 floats (start xyz, end xyz) per segment 
	 * @param steps_ 1 float per segment: at which distance between drawn segments (a power of two, in the units 
	 * of the segments) it is still needed. The largest float value for segments that are always drawn.
	 * @param colorsRGBA 4 bytes per segment end (8 per segment), or null 
	 */
	public synchronized void setData(final float[] segments_, final float[] steps_, final ByteBuffer colorsRGBA)
	{
		if(segments_ == null || segments_.length % 6 != 0)
		{
			throw new IllegalArgumentException("Segments must hold 6 floats each.");
		}
		if(steps_ == null || steps_.length != segments_.length / 6)
		{
			throw new IllegalArgumentException("Steps must hold 1 float per segment.");
		}
		if(colorsRGBA != null && colorsRGBA.limit() != segments_.length / 6 * 8)
		{
			throw new IllegalArgumentException("Colors must hold 8 bytes per segment.");
		}
		segments = segments_;
		steps = steps_;
		colors = colorsRGBA;
		initialized = false;
	}
	
	/** removes the data (and frees CPU memory), GPU buffers are kept until releaseGPU **/
	public synchronized void clearData()
	{
		segments = null;
		steps = null;
		colors = null;
		initialized = false;
	}
	
	/** new colors for the same segments, uploaded with glBufferSubData. Rendering thread only. **/
	public synchronized void updateColors(final GL3 gl, final ByteBuffer colorsRGBA)
	{
		if(segments == null || colorsRGBA == null || colorsRGBA.limit() != segments.length / 6 * 8)
		{
			throw new IllegalArgumentException("Colors must hold 8 bytes per segment of the current data.");
		}
		final boolean bHadColors = colors != null;
		colors = colorsRGBA;
		if(initialized && bBuffersGenerated && bHadColors && bColorsGPU)
		{
			final ByteBuffer c = colors.duplicate();
			c.rewind();
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, gpuBuffers[ 1 ] );
			gl.glBufferSubData( GL.GL_ARRAY_BUFFER, 0, c.limit(), c );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		}
		else
		{
			initialized = false;
		}
	}
	
	public boolean hasColors()
	{
		return colors != null;
	}
	
	public void setColor(final Color color_in)
	{
		l_color = new Vector4f(color_in.getComponents(null));
	}
	
	public void setUseColors(final boolean bUse)
	{
		bUseColors = bUse;
	}
	
	public void setLineWidth(final float fWidth)
	{
		fLineWidth = Math.max( 0.1f, fWidth );
	}
	
	public float getLineWidth()
	{
		return fLineWidth;
	}
	
	private synchronized boolean initGPU(final GL3 gl)
	{
		if(segments == null)
			return false;
		if(!bBuffersGenerated)
		{
			gl.glGenBuffers( gpuBuffers.length, gpuBuffers, 0 );
			final int[] tmpVAO = new int[1];
			gl.glGenVertexArrays( 1, tmpVAO, 0 );
			vao = tmpVAO[ 0 ];
			bBuffersGenerated = true;
		}
		final FloatBuffer segBuff = FloatBuffer.wrap( segments );
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, gpuBuffers[ 0 ] );
		gl.glBufferData( GL.GL_ARRAY_BUFFER, segments.length * Float.BYTES, segBuff, GL.GL_STATIC_DRAW );
		
		gl.glBindVertexArray( vao );
		gl.glVertexAttribPointer( 0, 3, GL_FLOAT, false, 6 * Float.BYTES, 0 );
		gl.glEnableVertexAttribArray( 0 );
		gl.glVertexAttribDivisor( 0, 1 );
		gl.glVertexAttribPointer( 1, 3, GL_FLOAT, false, 6 * Float.BYTES, 3 * Float.BYTES );
		gl.glEnableVertexAttribArray( 1 );
		gl.glVertexAttribDivisor( 1, 1 );
		
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, gpuBuffers[ 2 ] );
		gl.glBufferData( GL.GL_ARRAY_BUFFER, steps.length * Float.BYTES, FloatBuffer.wrap( steps ), GL.GL_STATIC_DRAW );
		gl.glVertexAttribPointer( 4, 1, GL_FLOAT, false, Float.BYTES, 0 );
		gl.glEnableVertexAttribArray( 4 );
		gl.glVertexAttribDivisor( 4, 1 );
		
		if(colors != null)
		{
			final ByteBuffer c = colors.duplicate();
			c.rewind();
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, gpuBuffers[ 1 ] );
			gl.glBufferData( GL.GL_ARRAY_BUFFER, c.limit(), c, GL.GL_STATIC_DRAW );
			gl.glVertexAttribPointer( 2, 4, GL_UNSIGNED_BYTE, true, 8, 0 );
			gl.glEnableVertexAttribArray( 2 );
			gl.glVertexAttribDivisor( 2, 1 );
			gl.glVertexAttribPointer( 3, 4, GL_UNSIGNED_BYTE, true, 8, 4 );
			gl.glEnableVertexAttribArray( 3 );
			gl.glVertexAttribDivisor( 3, 1 );
			bColorsGPU = true;
		}
		else
		{
			gl.glDisableVertexAttribArray( 2 );
			gl.glDisableVertexAttribArray( 3 );
			bColorsGPU = false;
		}
		gl.glBindVertexArray( 0 );
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		nSegmentsGPU = segments.length / 6;
		initialized = true;
		return true;
	}
	
	@Override
	public void draw( final GL3 gl, final Matrix4fc pvm, final Matrix4fc vm, final int [] screen_size, final int nTimePoint, final AlphaType alphaType)
	{
		if(!initialized)
		{
			if(!initGPU( gl ))
				return;
		}
		if(nSegmentsGPU == 0)
			return;
		
		if(bRebuildShader)
		{
			initShader();
			bRebuildShader = false;
		}
		
		final JoglGpuContext context = JoglGpuContext.get( gl );
		
		final Matrix4f pvtm = new Matrix4f();
		pvm.mul( MatrixMath.affine( transform, new Matrix4f() ), pvtm );
		
		final int[] sizeVP = new int[4];
		gl.glGetIntegerv( GL.GL_VIEWPORT, sizeVP, 0 );
		
		prog.getUniformMatrix4f( "pvm" ).set( pvtm );
		prog.getUniform2f( "viewport" ).set( new Vector2f( sizeVP[2], sizeVP[3] ) );
		prog.getUniform1f( "thickness" ).set( fLineWidth );
		prog.getUniform1f( "antialias" ).set( fAntiAlias );
		prog.getUniform1f( "maxGap" ).set( MAX_GAP * fLineWidth );
		prog.getUniform4f( "colorMesh" ).set( l_color );
		prog.getUniform1i( "useColors" ).set( bUseColors && bColorsGPU ? 1 : 0 );
		
		if(clipState != 0 && clipInt != null)
		{
			prog.getUniform1i( "clipactive" ).set( clipState );
			prog.getUniform3f( "clipmin" ).set( clipInt, bvvpg.core.shadergen.MinMax.MIN );
			prog.getUniform3f( "clipmax" ).set( clipInt, bvvpg.core.shadergen.MinMax.MAX );
			final AffineTransform3D t = new AffineTransform3D();
			t.set( transform );
			t.preConcatenate( clipTransform.inverse() );
			prog.getUniformMatrix4f( "cliptransform" ).set( MatrixMath.affine( t, new Matrix4f() ) );
		}
		else
		{
			prog.getUniform1i( "clipactive" ).set( 0 );
		}
		
		prog.getUniform1i( "wOIT" ).set( alphaType == AlphaType.OIT ? 1 : 0 );
		prog.getUniform1f( "fnratio" ).set( BVVSettings.fnratio );
		prog.getUniform1f( "depthDecay" ).set( BVBSettings.fOITDepthDecay );
		
		prog.setUniforms( context );
		prog.use( context );
		
		gl.glBindVertexArray( vao );
		gl.glDrawArraysInstanced( GL.GL_TRIANGLE_STRIP, 0, 4, nSegmentsGPU );
		gl.glBindVertexArray( 0 );
	}
	
	@Override
	public void reload()
	{
		initShader();
		bRebuildShader = false;
		// new GL context, old buffers are gone
		bBuffersGenerated = false;
		initialized = false;
	}
	
	@Override
	public synchronized void releaseGPU(final GL3 gl)
	{
		if(!bBuffersGenerated)
			return;
		gl.glDeleteBuffers( gpuBuffers.length, gpuBuffers, 0 );
		gl.glDeleteVertexArrays( 1, new int[] {vao}, 0 );
		bBuffersGenerated = false;
		initialized = false;
	}
}
