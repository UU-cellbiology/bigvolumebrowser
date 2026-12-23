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

import bvvpg.source.converters.GammaConverterSetup;
import bvvpg.vistools.BvvStackSource;

/**
 * How a volume is rendered, as far as picking is concerned: the render type and the mapping of
 * pixel values to opacity (the same formula as bvv-playground's shader).
 */
public class RenderSettings
{
	public static final int MAX_INTENSITY = 0, VOLUMETRIC = 1, SURFACE = 2;
	
	/** {@link #MAX_INTENSITY}, {@link #VOLUMETRIC} or {@link #SURFACE} **/
	public final int type;
	
	/** pixel values mapped to opacity 0 and 1 **/
	public final double alphaMin, alphaMax;
	
	/** opacity = ((v - alphaMin) / (alphaMax - alphaMin))^(1 / alphaGamma) **/
	public final double alphaGamma;
	
	public RenderSettings(final int type, final double alphaMin, final double alphaMax, final double alphaGamma)
	{
		this.type = type;
		this.alphaMin = alphaMin;
		this.alphaMax = alphaMax;
		this.alphaGamma = alphaGamma;
	}
	
	public static RenderSettings maxIntensity()
	{
		return new RenderSettings( MAX_INTENSITY, 0, 1, 1 );
	}
	
	public static RenderSettings volumetric(final double alphaMin, final double alphaMax, final double alphaGamma)
	{
		return new RenderSettings( VOLUMETRIC, alphaMin, alphaMax, alphaGamma );
	}
	
	/** a surface where pixel values reach the threshold (in BVB, the top of the alpha range) **/
	public static RenderSettings surface(final double threshold)
	{
		return new RenderSettings( SURFACE, threshold - 1.0, threshold, 1.0 );
	}
	
	/** the current settings of a source in BVB **/
	public static RenderSettings of(final BvvStackSource< ? > bvvSource)
	{
		final GammaConverterSetup gc = ( GammaConverterSetup ) bvvSource.getConverterSetups().get( 0 );
		return new RenderSettings( gc.getRenderType(), gc.getAlphaRangeMin(), gc.getAlphaRangeMax(), gc.getAlphaGamma() );
	}
	
	/** opacity of a pixel value, 0 to 1; for a surface, either 0 or 1 **/
	public double opacity(final double value)
	{
		final double range = Math.max( alphaMax - alphaMin, Double.MIN_NORMAL );
		final double normalized = Math.min( Math.max( ( value - alphaMin ) / range, 0.0 ), 1.0 );
		final double alpha = Math.pow( normalized, 1.0 / alphaGamma );
		if(type == SURFACE)
			return alpha < 0.99999 ? 0.0 : 1.0;
		return alpha;
	}
}
