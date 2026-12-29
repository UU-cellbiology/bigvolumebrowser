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
package bvb.io;

import java.util.Map;

import ch.epfl.biop.bdv.img.bioformats.BioFormatsOpener;
import ch.epfl.biop.bdv.img.opener.Opener;
import ch.epfl.biop.bdv.img.opener.OpenerSettings;
import ch.epfl.biop.bdv.img.pyramidize.PyramidizeOpener;

import loci.formats.IFormatReader;
import loci.formats.ReaderWrapper;

import ome.units.UNITS;
import ome.units.quantity.Length;

import net.imglib2.realtransform.AffineTransform3D;

/**
 * Opens an image with Bio-Formats, with Z and T swapped: for z-stacks whose file says they are 
 * a time series of single planes (TIFFs without metadata, for example).
 * The planes are still read from the file when they are needed.
 */
class SwapZTOpenerSettings extends OpenerSettings
{
	/** same as the default of OpenerSettings **/
	private static final int READER_POOL_SIZE = 10;
	
	private final String sUnit;
	
	private final boolean bPyramidize;
	
	SwapZTOpenerSettings(final String sFilename, final int nSeries, final String sUnit_, final boolean bPyramidize_)
	{
		sUnit = sUnit_;
		bPyramidize = bPyramidize_;
		bioFormatsBuilder().location( sFilename ).setSerie( nSeries ).unit( sUnit ).cornerPositionConvention();
	}
	
	@Override
	public Opener< ? > create(final Map< String, Object > cachedObjects) throws Exception
	{
		final Opener< ? > opener = new SwapZTOpener( getLocation(), getSeries(), sUnit, cachedObjects );
		setNChannels( opener.getNChannels() );
		//same rule as in OpenerSettings
		if(bPyramidize && opener.getNumMipmapLevels() == 1
				&& opener.getDimensions()[0].dimension( 0 ) > THRESHOLD_PYRAMIDIZE_PIX
				&& opener.getDimensions()[0].dimension( 1 ) > THRESHOLD_PYRAMIDIZE_PIX)
		{
			return new PyramidizeOpener<>( opener );
		}
		return opener;
	}
	
	/** gets the sizes and pixels of the image from readers with swapped Z and T **/
	private static class SwapZTOpener extends BioFormatsOpener
	{
		SwapZTOpener(final String sFilename, final int nSeries, final String sUnit, final Map< String, Object > cachedObjects) throws Exception
		{
			super( null, sFilename, nSeries, 
					new AffineTransform3D().getRowPackedCopy(), new AffineTransform3D().getRowPackedCopy(), false,
					new Length( 1, UNITS.MICROMETER ), new Length( 1, UNITS.MICROMETER ), sUnit, 
					READER_POOL_SIZE, true, new int[] {512, 512, 1}, 
					false, cachedObjects, -1, false, "" );
		}
		
		/** called by the constructor of BioFormatsOpener too **/
		@Override
		public IFormatReader getNewReader()
		{
			return new SwapZTReader( super.getNewReader() );
		}
	}
	
	/** Bio-Formats reader that gives Z as T and T as Z **/
	static class SwapZTReader extends ReaderWrapper
	{
		SwapZTReader(final IFormatReader reader)
		{
			super( reader );
		}
		
		@Override
		public int getSizeZ()
		{
			return super.getSizeT();
		}
		
		@Override
		public int getSizeT()
		{
			return super.getSizeZ();
		}
		
		@Override
		public int getIndex(final int z, final int c, final int t)
		{
			return super.getIndex( t, c, z );
		}
		
		@Override
		public int[] getZCTCoords(final int index)
		{
			final int[] zct = super.getZCTCoords( index );
			return new int[] {zct[2], zct[1], zct[0]};
		}
		
		@Override
		public String getDimensionOrder()
		{
			return super.getDimensionOrder().replace( 'Z', '_' ).replace( 'T', 'Z' ).replace( '_', 'T' );
		}
	}
}
