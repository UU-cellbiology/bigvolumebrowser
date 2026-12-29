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
package bvb.gui.data;

import bvvpg.vistools.BvvStackSource;

import java.awt.image.IndexColorModel;

import net.imglib2.RealInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.ARGBType;

import bdv.tools.transformation.TransformedSource;
import bdv.util.Bounds;
import bdv.viewer.ConverterSetups;
import bdv.viewer.Source;
import bvvpg.source.converters.ConverterSetupsPG;
import bvvpg.source.converters.GammaConverterSetup;

public class BVVSourceSettings
{
	
	boolean bLUT = false;
	
	ARGBType color = null;
	
	IndexColorModel lutICM = null;
	
	String sLUTName = "";
	
	double dDispMin = 0;
	
	double dDispMax = 65535;
	
	/** slider ends, null: unknown **/
	Bounds dispBounds = null;
	
	double dDispGamma = 1.0;
	
	double dAlphaMin = 0;
	
	double dAlphaMax = 65535;
	
	Bounds alphaBounds = null;
	
	double dAlphaGamma = 1.0;
	
	int nRenderType = 0;
	
	int nInterpType = 0;
	
	/** see bvvpg.source.converters.Clippable3D **/
	int nClipState = 0;
	
	/** null: never clipped **/
	RealInterval clipInterval = null;
	
	final AffineTransform3D clipTransform = new AffineTransform3D();
	
	/** position, rotation and scale set in the Transform card **/
	final AffineTransform3D fixedTransform = new AffineTransform3D();
	
	boolean bVisible = true;
	

	public BVVSourceSettings(BvvStackSource<?> bvvS)
	{
		GammaConverterSetup convS = ( GammaConverterSetup ) bvvS.getConverterSetups().get( 0 );
		if(convS.getLUTSize() > 0)
		{
			bLUT = true;
			lutICM = convS.getLutICM();
			sLUTName = convS.getLUTName();
		}
		else
		{
			bLUT = false;
			color = convS.getColor();
		}
		//bVisible = bvvS..getSources().
		dDispMin =  convS.getDisplayRangeMin();
		dDispMax = convS.getDisplayRangeMax();
		final ConverterSetups setups = bvvS.getBvvHandle().getConverterSetups();
		dispBounds = setups.getBounds().getBounds( convS );
		if(setups instanceof ConverterSetupsPG)
			alphaBounds = (( ConverterSetupsPG )setups).getBoundsAlpha().getBounds( convS );
		dDispGamma = convS.getDisplayGamma();
		dAlphaMin = convS.getAlphaRangeMin();
		dAlphaMax = convS.getAlphaRangeMax();
		dAlphaGamma = convS.getAlphaGamma();
		nRenderType = convS.getRenderType();
		nInterpType = convS.getVoxelRenderInterpolation();
		nClipState = convS.getClipState();
		clipInterval = convS.getClipInterval();
		convS.getClipTransform( clipTransform );
		final Source< ? > src = bvvS.getSources().get( 0 ).getSpimSource();
		if(src instanceof TransformedSource)
			(( TransformedSource< ? > )src).getFixedTransform( fixedTransform );
		
		bVisible = bvvS.getBvvHandle().getViewerPanel().state().isSourceVisible( 
				bvvS.getSources().get( 0 ) );
	}
	
	public void applyStoredSettings(BvvStackSource<?> bvvS)
	{
		if(color == null && lutICM == null)
			return;
		
		if(!bLUT)
		{
			bvvS.setColor( color );
		}
		else
		{
			bvvS.setLUT( lutICM, sLUTName );
		}
		//bounds first, a range outside of them would be cut
		if(dispBounds != null)
			bvvS.setDisplayRangeBounds( dispBounds.getMinBound(), dispBounds.getMaxBound() );
		if(alphaBounds != null)
			bvvS.setAlphaRangeBounds( alphaBounds.getMinBound(), alphaBounds.getMaxBound() );
		bvvS.setDisplayRange( dDispMin, dDispMax );
		bvvS.setDisplayGamma( dDispGamma );
		//after the display range, which sets the alpha range too
		bvvS.setAlphaRange( dAlphaMin, dAlphaMax );
		bvvS.setAlphaGamma( dAlphaGamma );
		bvvS.setRenderType( nRenderType );
		bvvS.setVoxelRenderInterpolation( nInterpType );
		//the clip box is in world coordinates: the volume has to be at its place too
		applyStoredTransform( bvvS );
		applyStoredClipping( bvvS );
		bvvS.setActive( bVisible );
	}
	
	private void applyStoredTransform(final BvvStackSource<?> bvvS)
	{
		final Source< ? > src = bvvS.getSources().get( 0 ).getSpimSource();
		if(src instanceof TransformedSource)
			(( TransformedSource< ? > )src).setFixedTransform( fixedTransform );
	}
	
	/** the Clipping card reads its ranges, rotation and center from these **/
	private void applyStoredClipping(final BvvStackSource<?> bvvS)
	{
		if(clipInterval != null)
			bvvS.setClipInterval( clipInterval );
		bvvS.setClipTransform( clipTransform );
		//last, so that the volume is never clipped by a wrong box
		bvvS.setClipState( nClipState );
	}
	
}
