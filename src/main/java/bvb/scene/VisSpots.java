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


import com.jogamp.opengl.GL;
import com.jogamp.opengl.GL3;

import bvb.core.BVBSettings;
import bvb.core.BVVSettings;
import bvb.shapes.BasicShape.AlphaType;

import net.imglib2.RealPoint;
import net.imglib2.realtransform.AffineTransform3D;

import java.awt.Color;
import java.nio.FloatBuffer;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector4f;

import bvvpg.core.backend.jogl.JoglGpuContext;
import bvvpg.core.shadergen.Shader;
import bvvpg.core.util.MatrixMath;

import static com.jogamp.opengl.GL.GL_FLOAT;
import static com.jogamp.opengl.GL.GL_TEXTURE0;
import static com.jogamp.opengl.GL.GL_TEXTURE_2D;

/** class that draws point of specific shape and filling type **/

public class VisSpots extends AbstractClipTransformVis
{
	public static final int RENDER_FILLED = 0, RENDER_OUTLINE = 1, RENDER_GAUSS = 2; 

	public static final int SHAPE_ROUND = 0, SHAPE_SQUARE = 1; 
	
	public static final int SHADE_PLANE = 0, SHADE_INDIVIDUAL = 1, SHADE_EDL = 2;
	
	private Shader prog;

	//buffers
	private int vao;
	private int quadVbo;
	private int posVbo ;
	private int sizeVbo ;
	private int propertyVbo;
	private int colorsVbo;
	
	private boolean bBuffersGenerated = false;
	
	private Vector4f l_color;
	
	public float fSpotSize;
	
	public float fSizeScale = 1.0f;
	
	private int renderType = 0;
	
	private int spotShape = 0;
	
	private int spotShade = 0;
	
	float vertices[] = null; 
	
	float spotSizes[] = null;
	
	float property[] = null; 
	
	float colors[] = null; 
	
	private int nSpotsN;
	
	private boolean initialized;
	
	volatile boolean bLocked = false;
	
	LUTUploaderGPU lutGPU = null;
	
	boolean bInvertLUT = false;
	 
	private int nMapLUTMode = 0;
	
	final float [] fMapLUTMinRange = new float[2];
	
	float fMapLUTGamma = 1.0f;
	
	boolean bInvertAlpha = false;
	 
	private int nMapAlphaMode = 0;
	
	final float [] fMapAlphaMinRange = new float[2];
	
	float fMapAlphaGamma = 1.0f;
	
	float fExtraAlpha = 1.0f;
	
	boolean reInitColors = false;
	
	AlphaType currentAlphaMode = AlphaType.OIT;
	
	boolean bCurrMSAA = BVBSettings.bMultiSampleSpots;
	
	float [] prevViewAndOffset = new float[4];
	
	final FastCpuSplatSorter splatSorter = new FastCpuSplatSorter();
	
	private static final float ROTATION_THRESHOLD_SQ = 0.05f; // ~1.28 degrees change
	private static final float TRANSLATION_THRESHOLD_SQ = 0.01f; // Adjust based on scene scale
	
	public VisSpots()
	{

	}

	void buildSpotsShader(final AlphaType alphaType)
	{
		prog = ShaderSpots.buildSpotsShader(this, alphaType);
	}
	
	/** constructor with multiple vertices **/
	public VisSpots(final float fSpotSize_, final Color color_in, final int nShape_, final int nRenderType_)
	{
		this();
		
		fSpotSize = Math.abs(fSpotSize_);
		
		l_color = new Vector4f(color_in.getComponents(null));		
		
		renderType = nRenderType_;
		
		spotShape = nShape_;
		
		vertices = new float [nSpotsN * 3]; //assume 3D
	}
	
	void setVertices( List< RealPoint > points)
	{
		int i,j;	
		
		nSpotsN = points.size();
		
		vertices = new float [nSpotsN * 3]; //assume 3D
	
		for (i = 0; i < nSpotsN; i++)
		{
			for (j = 0; j < 3; j++)
			{
				vertices[i*3+j] = points.get(i).getFloatPosition(j);
			}			
		}		
		initialized = false;
	}

	
	/** any of the last two arguments can be null **/
	public void setVertices( final List< RealPoint > points, final float [] spotSizes_, final float [] property_)
	{	
		setVertices(points);

		if(spotSizes_ != null)
		{
			if(points.size() != spotSizes_.length)
			{
				System.err.println( "Number of spots is not equal to number of sizes records!");
				return;
			}	
			setSizes(spotSizes_);
		}
		
		if(property_ != null)
		{
			if(points.size() != property_.length)
			{
				System.err.println( "Number of spots is not equal to number of spot property records!");
				return;
			}	
			setProperty(property_);
		}
		initialized = false;
	}
	
	void setSizes(final float [] spotSizes_)
	{
		if(vertices == null)
		{
			System.err.println( "Error setting spot sizes, first coordinates need to be initialized!");
			return;
		}
		
		if(vertices.length/3 != spotSizes_.length)
		{
			System.err.println( "Number of spots is not equal to the provided number of sizes.");
			return;
		}
		spotSizes = new float[spotSizes_.length];
		
		for (int i = 0; i < spotSizes_.length; i++)
		{
			spotSizes[i] = spotSizes_[i];
		}
		
		fSpotSize = -1.0f;
		
	}
	
	void setProperty(final float [] property_)
	{
		if(vertices == null)
		{
			System.err.println( "Error setting up spots properties, first coordinates need to be initialized!");
			return;
		}
		
		if(vertices.length / 3 != property_.length)
		{
			System.err.println( "Number of spots is not equal to number of provided property items");
			return;
		}
		property = new float[property_.length];
		
		for (int i = 0; i < property_.length; i++)
		{
			property[i] = property_[i];
		}
				
	}
	
	public void setColors(final float [] colors_)
	{
		if(vertices == null)
		{
			System.err.println( "Error setting up spots colors, first coordinates need to be initialized!");
			return;
		}
		if(vertices.length/3 != colors_.length/4)
		{
			System.err.println( "Number of spots is not equal to number of provided colors");
			return;
		}
		
		colors = new float[colors_.length];
		
		for (int i = 0; i < colors_.length; i++)
		{
			colors[i] = colors_[i];
		}
		if(initialized)
		{
			reInitColors = true;
		}
	}
	
	public boolean hasColors()
	{
		return colors != null;
	}
	
	/** 
	 * Sets all spots at once (the arrays are used, not copied). 
	 * Which per-spot buffers exist is fixed at the first upload: call {@link #releaseGPU(GL3)} 
	 * before this when sizes or colors appear or disappear.
	 * @param xyz 3 floats per spot
	 * @param diameters one per spot, or null to keep the fixed size (see {@link #setSize(float)})
	 * @param rgba 4 floats (0..1) per spot, or null for the spot color
	 */
	public void setSpots(final float[] xyz, final float[] diameters, final float[] rgba)
	{
		if(xyz == null || xyz.length % 3 != 0)
			throw new IllegalArgumentException("Spot coordinates must hold 3 floats per spot.");
		final int n = xyz.length / 3;
		if(diameters != null && diameters.length != n)
			throw new IllegalArgumentException("Number of spots is not equal to number of sizes.");
		if(rgba != null && rgba.length != n * 4)
			throw new IllegalArgumentException("Number of spots is not equal to number of colors.");
		final boolean bSizesBefore = fSpotSize < 0.0f;
		final boolean bColorsBefore = colors != null;
		vertices = xyz;
		nSpotsN = n;
		spotSizes = diameters;
		if(diameters != null)
		{
			fSpotSize = -1.0f;
		}
		else if(fSpotSize < 0.0f)
		{
			fSpotSize = 1.0f;
		}
		property = null;
		colors = rgba;
		reInitColors = false;
		if(bSizesBefore != (fSpotSize < 0.0f) || bColorsBefore != (colors != null))
		{
			requestShaderRebuild();
		}
		initialized = false;
	}
	
	/** frees GPU buffers, rendering thread only **/
	@Override
	public void releaseGPU(final GL3 gl)
	{
		if(!bBuffersGenerated)
			return;
		gl.glDeleteBuffers( 5, new int[] {quadVbo, posVbo, sizeVbo, propertyVbo, colorsVbo}, 0 );
		gl.glDeleteVertexArrays( 1, new int[] {vao}, 0 );
		bBuffersGenerated = false;
		initialized = false;
	}
	
	public void setMapAlphaMode(int nMapAlphaMode_)
	{
		nMapAlphaMode = nMapAlphaMode_;
		requestShaderRebuild();
	}
	
	public int getMapAlphaMode()
	{
		return nMapAlphaMode;
	}

	public void setMapLUTMode(final int nMapLUTMode_)
	{
		nMapLUTMode = nMapLUTMode_;
		requestShaderRebuild();
	}
	
	public void setInvertedLUT(boolean bInv)
	{
		bInvertLUT = bInv;
		requestShaderRebuild();
	}
	
	public boolean isInvertedLUT()
	{
		return bInvertLUT;
	}
	
	public void setMapLUTRange(final float fMin, final float fMax)
	{
		fMapLUTMinRange[0] = fMin;
		fMapLUTMinRange[1] = fMax - fMin;
	}
	
	public void setInvertedAlpha(boolean bInv)
	{
		bInvertAlpha = bInv;
		requestShaderRebuild();
	}
	
	public boolean isInvertedAlpha()
	{
		return bInvertAlpha;
	}
	
	public void setMapAlphaRange(final float fMin, final float fMax)
	{
		fMapAlphaMinRange[0] = fMin;
		fMapAlphaMinRange[1] = fMax - fMin;
	}
	
	public void setExtraAlphaCoefficient(final float dCoeff)
	{
		fExtraAlpha = dCoeff;
	}
	
	public float getExtraAlphaCoefficient()
	{
		return fExtraAlpha;
	}
	
	public void setSizeScale(final float fSizeScale_)
	{
		fSizeScale = fSizeScale_;
	}
	
	public float getSizeScale()
	{
		return fSizeScale;
	}
	
	public int getMapLUTMode()
	{
		return nMapLUTMode;
	}
	
	public void setMapLUTGamma(final float fGamma)
	{
		fMapLUTGamma = fGamma;
	}
	
	public void setMapAlphaGamma(final float fGamma)
	{
		fMapAlphaGamma = fGamma;
	}
	
	public void setLUTUploaderGPU (final LUTUploaderGPU lutGPU)
	{
		this.lutGPU = lutGPU;
	}
	
	public void setColor(Color pointColor) 
	{		
		l_color = new Vector4f(pointColor.getComponents(null));		
	}
	
	public Color getColor() 
	{
		return new Color(l_color.x, l_color.y, l_color.z, l_color.w);
	}
	
	public void setSize(float fSpotSize_)
	{
		fSpotSize = fSpotSize_;
		initialized = false;
	}
	
	public float getSize()
	{
		return fSpotSize;
	}
	
	/** 0 - filled, 1 - outline **/
	public void setRenderType(int nRenderType_)
	{
		renderType = nRenderType_;
		requestShaderRebuild();
	}
	
	public int getRenderType()
	{
		return renderType;
	}
	
	/** 0 - round, 1 - square **/
	public void setShape(int nShape_)
	{
		spotShape = nShape_;	
		requestShaderRebuild();
	}
	
	public int getShape()
	{
		return spotShape;
	}
	
	/** only for round filled spots 
	 * 0 - plain, 1 - shaded **/
	public void setShade(int nShade_)
	{
		spotShade = nShade_;	
		requestShaderRebuild();
	}
	
	public int getShade()
	{
		return spotShade;
	}	
	
	private void generateBuffers(final GL3 gl )
	{
		
		final int[] tmp = new int[ 5 ];
		gl.glGenBuffers( 5, tmp, 0 );
		quadVbo = tmp [ 0 ];
		posVbo = tmp[ 1 ];
		sizeVbo = tmp[ 2 ];
		propertyVbo = tmp[ 3 ];
		colorsVbo = tmp[ 4 ];
		
		gl.glGenVertexArrays( 1, tmp, 0 );
		vao = tmp[ 0 ];
		
		//this can be done once
		
		gl.glBindVertexArray( vao );
		
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, quadVbo );
		gl.glVertexAttribPointer(0, 2, GL.GL_FLOAT, false, 2 * Float.BYTES, 0);
		gl.glEnableVertexAttribArray(0);

		
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, posVbo );
		gl.glVertexAttribPointer( 1, 3, GL_FLOAT, false, 3 * Float.BYTES, 0 );
		gl.glEnableVertexAttribArray( 1 );
		gl.glVertexAttribDivisor(1, 1);
		
		if( fSpotSize < 0.0f )
		{
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, sizeVbo );
			gl.glVertexAttribPointer( 2, 1, GL_FLOAT, false, Float.BYTES, 0 );
			gl.glEnableVertexAttribArray( 2 );
			gl.glVertexAttribDivisor(2, 1);
		}
		if( property != null )
		{		
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, propertyVbo );
			gl.glVertexAttribPointer( 3, 1, GL_FLOAT, false, Float.BYTES, 0 );
			gl.glEnableVertexAttribArray( 3 );
			gl.glVertexAttribDivisor(3, 1);
		}
		
		if( colors != null )
		{		
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, colorsVbo );
			gl.glVertexAttribPointer( 4, 4, GL_FLOAT, false, 4 * Float.BYTES, 0 );
			gl.glEnableVertexAttribArray( 4 );
			gl.glVertexAttribDivisor(4, 1);
		}
		
		gl.glBindVertexArray( 0 );
		
		bBuffersGenerated = true;
	}
	
	private void init( final GL3 gl )
	{
		
		while (bLocked)
		{
			try
			{
				Thread.sleep( 10 );
			}
			catch ( InterruptedException exc )
			{
				exc.printStackTrace();
			}
		}
		
		bLocked = true;		

		//quad per point 
		float[] quadVertices = {
			    -0.5f, -0.5f,
			     0.5f, -0.5f,
			    -0.5f,  0.5f,
			     0.5f,  0.5f
			};
		
		// ..:: VERTEX BUFFERS & ARRAY OBJECTS ::..

		if(!bBuffersGenerated)
		{
			generateBuffers( gl );
		}

		//upload data to GPU
		// ..:: QUAD BUFFER ::..
		
		gl.glBindBuffer(GL.GL_ARRAY_BUFFER, quadVbo);
		gl.glBufferData(GL.GL_ARRAY_BUFFER, quadVertices.length * Float.BYTES, FloatBuffer.wrap(quadVertices), GL.GL_STATIC_DRAW);
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		
		// ..:: VERTEX BUFFER ::..

		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, posVbo );
		gl.glBufferData( GL.GL_ARRAY_BUFFER, vertices.length * Float.BYTES, FloatBuffer.wrap( vertices ), GL.GL_STATIC_DRAW );
		gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );

		// ..:: RADIUS BUFFER ::..

		if( fSpotSize < 0.0f )
		{
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, sizeVbo );
			gl.glBufferData( GL.GL_ARRAY_BUFFER, spotSizes.length * Float.BYTES, FloatBuffer.wrap( spotSizes ), GL.GL_STATIC_DRAW );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		}
		
		// ..:: PROPERTY BUFFER ::..

		if( property != null )
		{
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, propertyVbo );
			gl.glBufferData( GL.GL_ARRAY_BUFFER, property.length * Float.BYTES, FloatBuffer.wrap( property ), GL.GL_STATIC_DRAW );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		}
		
		// ..:: COLORS BUFFER ::..

		if( colors != null )
		{
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, colorsVbo );
			gl.glBufferData( GL.GL_ARRAY_BUFFER, colors.length * Float.BYTES, FloatBuffer.wrap( colors ), GL.GL_STATIC_DRAW );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
		}
		
		initialized = true;
		bLocked  = false;

	}
	
	private void reInitColors( GL3 gl )
	{
		while (bLocked)
		{
			try
			{
				Thread.sleep( 10 );
			}
			catch ( InterruptedException exc )
			{
				exc.printStackTrace();
			}
		}
		
		bLocked = true;
		gl.glBindVertexArray( vao );
		if( colors != null )
		{
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, colorsVbo );
			gl.glBufferData( GL.GL_ARRAY_BUFFER, colors.length * Float.BYTES, FloatBuffer.wrap( colors ), GL.GL_STATIC_DRAW );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, colorsVbo );
			gl.glVertexAttribPointer( 4, 4, GL_FLOAT, false, 4 * Float.BYTES, 0 );
			gl.glEnableVertexAttribArray( 4 );
			gl.glVertexAttribDivisor( 4, 1 );
			gl.glBindBuffer( GL.GL_ARRAY_BUFFER, 0 );

		}
		gl.glBindVertexArray( 0 );
		reInitColors = false;
		bLocked  = false;
	}
	
	@Override
	public void reload()
	{
		bRebuildShader = true;
		// new GL context, old buffers are gone
		bBuffersGenerated = false;
		initialized = false;
	}

	@Override
	public void draw(final GL3 gl, final Matrix4fc pvm, final Matrix4fc vm, final int [] screen_size , final int nTimePoint, final AlphaType alphaType)
	{
	
		//sort spots via depth
		if(BVBSettings.bSortSpotsAlphaMode && alphaType == AlphaType.ALPHA_OVER)
		{
			if(!viewVectorTheSame(vm))
			{
				splatSorter.sortBackToFront( nSpotsN, vertices, spotSizes, colors, prevViewAndOffset, colors != null, fSpotSize < 0.0f);
				initialized = false;
			}
		}
		
		if ( !initialized )
			init( gl );
		
		if(reInitColors)
			reInitColors( gl );
		
		while (bLocked)
		{
			try
			{
				Thread.sleep( 1 );
			}
			catch ( InterruptedException exc )
			{
				exc.printStackTrace();
			}
		}
		if(alphaType != currentAlphaMode)
		{
			bRebuildShader = true;
			currentAlphaMode = alphaType;
		}
		
		if(bCurrMSAA != BVBSettings.bMultiSampleSpots)
		{
			bCurrMSAA = BVBSettings.bMultiSampleSpots;
			bRebuildShader = true;
		}
		
		if(bRebuildShader)
		{
			buildSpotsShader( alphaType );
			bRebuildShader = false;
		}
		
		if(nMapLUTMode > 0 && lutGPU != null)
		{
			if(!lutGPU.initTexture(gl))
			{
				nMapLUTMode = 0;
			}		
		}

		
		//let's extract pure projection matrix
		final Matrix4f pureProj = new Matrix4f(pvm);
		final Matrix4f invView = new Matrix4f(vm);
		invView.invert();
		pureProj.mul(invView);
		
		//full view transform + object transform
		final Matrix4f vtm = new Matrix4f();
		//add transform
		final Matrix4f trM = MatrixMath.affine( transform, new Matrix4f() );
		vm.mul( trM, vtm );
		
		// point scale factor in the view space
		// taking into account possible shear
		final Vector2f pScale = getScaleFactorNoShear(vtm);
		JoglGpuContext context = JoglGpuContext.get( gl );
	
		//geometry
		prog.getUniformMatrix4f( "vm" ).set( vtm );
		prog.getUniformMatrix4f( "pm" ).set( pureProj );		
		prog.getUniform2f( "pScale" ).set( pScale );
		if(currentAlphaMode == AlphaType.OIT)
		{
			prog.getUniform1f( "depthDecay" ).set( BVBSettings.fOITDepthDecay );
			prog.getUniform1f( "fnratio" ).set( BVVSettings.fnratio );
		}
		
		prog.getUniform1f( "pointSizeReal" ).set( fSpotSize );
		
		if(fSpotSize < 0.0)
		{
			prog.getUniform1f( "fSizeScale" ).set( fSizeScale );			
		}
		else
		{
			prog.getUniform1f( "fSizeScale" ).set( 1.0f );			
		}

		prog.getUniform4f( "colorin" ).set( l_color );
		
		if(clipState != 0 && clipInt != null)
		{
			prog.getUniform1i("clipactive").set(clipState);
			prog.getUniform3f("clipmin").set(clipInt,bvvpg.core.shadergen.MinMax.MIN);
			prog.getUniform3f("clipmax").set(clipInt,bvvpg.core.shadergen.MinMax.MAX);
			final AffineTransform3D t = new AffineTransform3D();
			t.set( transform );
			t.preConcatenate( clipTransform.inverse() );
			prog.getUniformMatrix4f( "cliptransform" ).set( MatrixMath.affine(t, new Matrix4f()) );
		}	

		prog.getUniform1f("extraAlpha").set(fExtraAlpha);
		if(nMapAlphaMode > 0 )
		{
			prog.getUniform1i("nMapAlphaMode").set(nMapAlphaMode);
			prog.getUniform1f("alphaGamma").set(fMapAlphaGamma);
			prog.getUniform1f("alphaMin").set(fMapAlphaMinRange[0]);
			prog.getUniform1f("alphaRange").set(fMapAlphaMinRange[1]);		
		}		
		
		if(nMapLUTMode > 0 && lutGPU != null)
		{
			prog.getUniform1i("nMapLUTMode").set(nMapLUTMode);
			prog.getUniform1f("mapGamma").set(fMapLUTGamma);
			prog.getUniform1i("sizeLUT").set(lutGPU.getLUTSize());
			prog.getUniform1f("mapMin").set(fMapLUTMinRange[0]);
			prog.getUniform1f("mapRange").set(fMapLUTMinRange[1]);	
		}	

		prog.setUniforms( context );		
		prog.use( context );
		
		if(nMapLUTMode > 0)
		{
			gl.glActiveTexture( GL_TEXTURE0 );
			if(lutGPU.getTextureID() > 0)
			{
				gl.glBindTexture( GL_TEXTURE_2D, lutGPU.getTextureID() );
			}
		}
		gl.glBindVertexArray( vao );
		gl.glDrawArraysInstanced( GL.GL_TRIANGLE_STRIP, 0, 4, nSpotsN );
		gl.glBindVertexArray( 0 );		
		if(nMapLUTMode > 0)
		{
			if(lutGPU.getTextureID() > 0)
				gl.glBindTexture( GL_TEXTURE_2D, 0 );
		}

	}
	
	Vector2f getScaleFactorNoShear(final Matrix4f vtm)
	{
		final float[] m = new float[16];
		vtm.get( m ); // raw, sheared view matrix
		
		//Extract the basis vectors
		// Column 0: Basis X (Right vector)
		float rx = m[0];
		float ry = m[1];
		float rz = m[2];

		// Column 1: Basis Y (Up vector)
		float ux = m[4];
		float uy = m[5];
		float uz = m[6];
		
		// Extract the clean X-scale factor (represents true zoom)
		float trueZoomScale = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);

		// Normalize the Right vector to strip its scale, leaving pure direction
		float invScaleX = (trueZoomScale > 0.0f) ? 1.0f / trueZoomScale : 1.0f;
		float normRx = rx * invScaleX;
		float normRy = ry * invScaleX;
		float normRz = rz * invScaleX;

		//Remove any shear component (projection of Right onto Up) from the Up vector
		float dotRU = normRx * ux + normRy * uy + normRz * uz;
		float cleanUx = ux - dotRU * normRx;
		float cleanUy = uy - dotRU * normRy;
		float cleanUz = uz - dotRU * normRz;

		//Calculate the clean Y-scale factor just in case zoom/scale is non-uniform
		float trueScaleY = (float) Math.sqrt(cleanUx * cleanUx + cleanUy * cleanUy + cleanUz * cleanUz);
		
		return new Vector2f(trueZoomScale, trueScaleY);
	}
	
	boolean viewVectorTheSame(final Matrix4fc vm)
	{
		float vX = vm.m02();
	    float vY = vm.m12();
	    float vZ = vm.m22();
	    float vOffset = vm.m32();
	    
	    float lenSq = vX * vX + vY * vY + vZ * vZ;
	    if (lenSq < 1e-8f) return false; // Guard against degenerate zero matrix

	    float invLen = (float) (1.0 / Math.sqrt(lenSq));
	 // 2. Normalized unit direction vector [-1, 1]
	    vX *= invLen;
	    vY *= invLen;
	    vZ *= invLen;
	    
	    // Scale-normalized Z translation
	    vOffset *= invLen;

	    float dRotX = vX - prevViewAndOffset[0];
	    float dRotY = vY - prevViewAndOffset[1];
	    float dRotZ = vZ - prevViewAndOffset[2];
	    float rotDiffSq = dRotX * dRotX + dRotY * dRotY + dRotZ * dRotZ;

	    // 4. Normalized Translation Difference - Scale-Invariant
	    float dTransZ = vOffset - prevViewAndOffset[3];
	    float transDiffSq = dTransZ * dTransZ;
	    //System.out.println(Float.toString( transDiffSq ) + " "+Float.toString( rotDiffSq ));
	    if (rotDiffSq > ROTATION_THRESHOLD_SQ || transDiffSq > TRANSLATION_THRESHOLD_SQ) {
	    	prevViewAndOffset[0] = vX;
	        prevViewAndOffset[1] = vY;
	        prevViewAndOffset[2] = vZ;
	        prevViewAndOffset[3] = vOffset;
	        //System.out.println("resort!");
	        return false;
	    }
	    
	    	
	    return true;
	}
}
