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

import java.awt.image.IndexColorModel;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;

import net.imglib2.FinalDimensions;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.integer.UnsignedByteType;
import net.imglib2.type.numeric.integer.UnsignedShortType;
import net.imglib2.type.numeric.real.FloatType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bdv.spimdata.SequenceDescriptionMinimal;
import bdv.spimdata.SpimDataMinimal;
import ij.CompositeImage;
import ij.IJ;
import ij.ImagePlus;
import ij.plugin.LutLoader;
import ij.process.LUT;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.base.ViewSetupAttributes;
import mpicbg.spim.data.generic.sequence.BasicImgLoader;
import mpicbg.spim.data.generic.sequence.BasicViewSetup;
import mpicbg.spim.data.registration.ViewRegistration;
import mpicbg.spim.data.registration.ViewRegistrations;
import mpicbg.spim.data.sequence.Channel;
import mpicbg.spim.data.sequence.FinalVoxelDimensions;
import mpicbg.spim.data.sequence.TimePoint;
import mpicbg.spim.data.sequence.TimePoints;
import spimdata.util.Displaysettings;

// modified version of
// https://github.com/BIOP/bigdataviewer-image-loaders/blob/5d3a3d56da3e73052e34d64f301a0e3e8f9803ac/src/main/java/ch/epfl/biop/bdv/img/imageplus/ImagePlusToSpimData.java
public class ImagePlusToSpimDataBvv {

	static final private Logger logger = LoggerFactory.getLogger(
			ImagePlusToSpimDataBvv.class);

	// Function stolen and modified from bigdataviewer_fiji
	public static AbstractSpimData<?> getSpimData(ImagePlus imp)
			throws UnsupportedOperationException
	{
		// check the image type
		switch (imp.getType()) {
			case ImagePlus.GRAY8:
			case ImagePlus.GRAY16:
			case ImagePlus.GRAY32:
				break;
			default:
				String message = "Error in image " + imp.getShortTitle() +
						": Only 8-, 16- and 32-bit images are supported currently!";
				logger.error(message);
				throw new UnsupportedOperationException(message);
		}

		// get calibration and image size
		final double pw = imp.getCalibration().pixelWidth;
		final double ph = imp.getCalibration().pixelHeight;
		final double pd = imp.getCalibration().pixelDepth;
		String punit = imp.getCalibration().getUnit();
		if (punit == null || punit.isEmpty()) punit = "px";
		final FinalVoxelDimensions voxelSize = new FinalVoxelDimensions(punit, pw,
				ph, pd);
		final int w = imp.getWidth();
		final int h = imp.getHeight();
		final int d = imp.getNSlices();
		final FinalDimensions size = new FinalDimensions(w, h, d);
		
		final BasicImgLoader imgLoader;

		switch (imp.getType()) {
		case ImagePlus.GRAY8:
			
			imgLoader = new ImagePlusImageLoaderWeakRefCache<>(imp, new UnsignedByteType());
			//imgLoader = ImagePlusImageLoaderBvv.createUnsignedByteInstance(imp);
			break;
		case ImagePlus.GRAY16:
			imgLoader = new ImagePlusImageLoaderWeakRefCache<>(imp, new UnsignedShortType());
			//imgLoader = ImagePlusImageLoaderBvv.createUnsignedShortInstance(imp);
			break;
		case ImagePlus.GRAY32:
			imgLoader = new ImagePlusImageLoaderWeakRefCache<>(imp, new FloatType());
			//imgLoader = ImagePlusImageLoaderBvv.createFloatInstance(imp);
			break;
		default:
			return null;
		}

		final int numTimepoints = imp.getNFrames();
		final int numSetups = imp.getNChannels();
		ViewSetupAttributes.registerManually(XmlIoLutNameFIJI.class);
		// create setups from channels
		final HashMap<Integer, BasicViewSetup> setups = new HashMap<>(numSetups);
		for (int s = 0; s < numSetups; ++s) 
		{
			final BasicViewSetup setup = new BasicViewSetup(s, String.format(imp
					.getTitle() + " channel %d", s + 1), size, voxelSize);
						
			setup.setAttribute(new Channel(s + 1));
			Displaysettings ds = new Displaysettings(s + 1);
			imp.setPositionWithoutUpdate(s + 1, 1, 1);
			ds.min = imp.getDisplayRangeMin();
			ds.max = imp.getDisplayRangeMax();
			LUTNameFIJI lutName = new LUTNameFIJI(s + 1);
			
			if (imp.getType() == ImagePlus.COLOR_RGB) {
				ds.isSet = false;
				lutName.isSet = false;
			}
			else {
				ds.isSet = true;
				LUT[] luts = imp.getLuts();
				LUT lut = luts.length > s ? luts[s]:luts[0];
				ds.color = new int[] { lut.getRed(255), lut.getGreen(255), lut.getBlue(
						255), lut.getAlpha(255) };				
				
				lutName.sLUTName = getProperLUTName(lut);
				if(lutName.sLUTName == null)
				{
					lutName.sLUTName = "";
				}
				lutName.isSet = true;
			}
			setup.setAttribute(ds);
			setup.setAttribute(lutName);
			setups.put(s, setup);
		}

		// create timepoints
		final ArrayList<TimePoint> timepoints = new ArrayList<>(numTimepoints);

		for (int t = 0; t < numTimepoints; ++t)
			timepoints.add(new TimePoint(t));
		final SequenceDescriptionMinimal seq = new SequenceDescriptionMinimal(
				new TimePoints(timepoints), setups, imgLoader, null);

		// create ViewRegistrations from the images calibration
		final AffineTransform3D sourceTransform = getMatrixFromImagePlus(imp);
		
		final ArrayList<ViewRegistration> registrations = new ArrayList<>();
		for (int t = 0; t < numTimepoints; ++t)
			for (int s = 0; s < numSetups; ++s)
				registrations.add(new ViewRegistration(t, s, sourceTransform));

		final File basePath = new File(".");
		SpimDataMinimal spimData = new SpimDataMinimal(basePath, seq,
				new ViewRegistrations(registrations));
		
		return spimData;
	}
	
	/** the same pixels (not copied), look and calibration with Z and T swapped, imp itself is not changed **/
	public static ImagePlus swapZT(final ImagePlus imp)
	{
		final ImagePlus swapped = new ImagePlus( imp.getTitle(), imp.getStack() );
		swapped.setDimensions( imp.getNChannels(), imp.getNFrames(), imp.getNSlices() );
		swapped.setCalibration( imp.getCalibration().copy() );
		if(imp.isComposite())
		{
			final CompositeImage composite = new CompositeImage( swapped, imp.getDisplayMode() );
			composite.copyLuts( imp );
			return composite;
		}
		swapped.setLut( imp.getLuts()[0] );
		swapped.setDisplayRange( imp.getDisplayRangeMin(), imp.getDisplayRangeMax() );
		return swapped;
	}
	
	public static AffineTransform3D getMatrixFromImagePlus(ImagePlus imp) 
	{

		// Otherwise : use Calibration from ImagePlus
		if (imp.getCalibration() != null) {
			AffineTransform3D at3D = new AffineTransform3D();
			// Matrix built from calibration
			at3D.scale(imp.getCalibration().pixelWidth, imp
					.getCalibration().pixelHeight, imp.getCalibration().pixelDepth);
			at3D.translate(imp.getCalibration().xOrigin * imp
					.getCalibration().pixelWidth, imp.getCalibration().yOrigin * imp
					.getCalibration().pixelHeight, imp.getCalibration().zOrigin * imp
					.getCalibration().pixelDepth);
			return at3D;
		}

		// Default : returns identity
		return new AffineTransform3D();
	}
	
	/** this is pretty complicated method to get proper LUT name,
	 * but I could not find anything more simple **/
	public static String getProperLUTName(final LUT lut)
	{
		String[] allLuts = IJ.getLuts();
		for(int i = 0; i < allLuts.length; i++)
		{
			IndexColorModel icm = LutLoader.getLut(allLuts[i]);
			if(icm.equals( lut.getColorModel() ))
			{
				if(compareICM(icm, lut.getColorModel()))
				{
					return allLuts[i];
				}
			}
		}
		return null;
	}
	public static boolean compareICM(final IndexColorModel icm1, final IndexColorModel icm2)
	{
		if(icm1.getMapSize() != icm2.getMapSize())
			return false;
		final int size = icm1.getMapSize();

		final int [] all1 = new int [size];
		final int [] all2 = new int [size];

		icm1.getRGBs( all1 );
		icm2.getRGBs( all2 );
		for(int i = 0; i < size; i++)
		{
			if(all1[ i ] != all2[ i ])
				return false;
		}
		return true;
		
	}
}
