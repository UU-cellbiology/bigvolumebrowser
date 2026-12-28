package bvb.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import bdv.tools.transformation.TransformedSource;
import bdv.util.RandomAccessibleIntervalSource;
import bdv.util.RandomAccessibleIntervalSource4D;
import net.imglib2.img.array.ArrayImg;
import net.imglib2.img.array.ArrayImgs;
import net.imglib2.img.basictypeaccess.array.ShortArray;
import net.imglib2.type.numeric.integer.UnsignedShortType;

public class MiscTest
{
	/** a 3D image source is present at any timepoint: it has one, and counting it ends **/
	@Test( timeout = 5000 )
	public void staticSourceHasOneTimePoint()
	{
		final ArrayImg< UnsignedShortType, ShortArray > img = ArrayImgs.unsignedShorts( 4, 5, 6 );
		final RandomAccessibleIntervalSource< UnsignedShortType > src = new RandomAccessibleIntervalSource<>( img, new UnsignedShortType(), "3D" );
		assertEquals( 1, Misc.getNumTimePoints( src ) );
		// as BVB holds sources (the bounding box methods need it)
		final TransformedSource< UnsignedShortType > transformed = new TransformedSource<>( src );
		assertNotNull( Misc.getSourceBoundingBoxAllTP( transformed ) );
		assertNotNull( Misc.getSourceBoundingBoxAllTPNoFixed( transformed ) );
	}

	/** a time-lapse source has as many timepoints as its last axis **/
	@Test( timeout = 5000 )
	public void timeLapseSourceCountsItsTimePoints()
	{
		final ArrayImg< UnsignedShortType, ShortArray > img = ArrayImgs.unsignedShorts( 4, 5, 6, 3 );
		final RandomAccessibleIntervalSource4D< UnsignedShortType > src = new RandomAccessibleIntervalSource4D<>( img, new UnsignedShortType(), "4D" );
		assertEquals( 3, Misc.getNumTimePoints( src ) );
	}
}
