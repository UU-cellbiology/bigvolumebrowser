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
package bvb.examples;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import bvb.core.BigVolumeBrowser;
import bvb.io.LiveTiffStack;
import ij.IJ;
import ij.ImageJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.io.FileSaver;
import ij.process.ShortProcessor;

/** Simulates a microscope writing a z-stack as TIFF files of 32 planes each
 * (tiff001.tif, tiff002.tif, ...) and shows it in BVB while it is being written. **/
public class Example004LiveTiffStack
{
	static final int NX = 256, NY = 256, NZ = 200, PLANES_PER_FILE = 32;

	static final long MS_BETWEEN_FILES = 1500;

	public static void main( final String[] args ) throws IOException
	{
		new ImageJ();

		final File dir = Files.createTempDirectory( "bvb-live-" ).toFile();
		IJ.log( "Writing to " + dir.getAbsolutePath() );

		BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "" );

		// declare the full stack up front; files appear later
		final LiveTiffStack live = new LiveTiffStack( dir, "tiff%03d.tif", 1,
				NX, NY, NZ, PLANES_PER_FILE, 16,
				new double[] { 1, 1, 2 }, "um" );
		live.addFileReadyListener( k -> IJ.log( "file " + ( k + 1 ) + "/" + live.numFiles() + " visible" ) );
		live.addCompleteListener( () -> IJ.log( "acquisition complete" ) );

		bvb.addLiveTiffStack( live, "live stack", 250 ).getB().get( 0 ).setDisplayRange( 0, 4000 );
		bvb.bvbActions.actionCenterView();

		// the "microscope"
		final Thread writer = new Thread( () -> {
			try
			{
				final int nFiles = ( NZ + PLANES_PER_FILE - 1 ) / PLANES_PER_FILE;
				for ( int k = 0; k < nFiles; k++ )
				{
					Thread.sleep( MS_BETWEEN_FILES );
					final int z0 = k * PLANES_PER_FILE;
					final int nPl = Math.min( PLANES_PER_FILE, NZ - z0 );
					final ImageStack stack = new ImageStack( NX, NY );
					for ( int z = z0; z < z0 + nPl; z++ )
						stack.addSlice( gyroidPlane( z ) );
					// written straight to the final name, so the watcher has to cope with half-written files
					new FileSaver( new ImagePlus( "chunk", stack ) )
						.saveAsTiffStack( new File( dir, String.format( "tiff%03d.tif", k + 1 ) ).getAbsolutePath() );
				}
			}
			catch ( final InterruptedException e )
			{
				Thread.currentThread().interrupt();
			}
		}, "fake-microscope" );
		writer.setDaemon( true );
		writer.start();
	}

	static ShortProcessor gyroidPlane( final int z )
	{
		final short[] pix = new short[ NX * NY ];
		final double w = 2.0 * Math.PI / 40.;
		for ( int y = 0; y < NY; y++ )
			for ( int x = 0; x < NX; x++ )
			{
				double g = Math.sin( x * w ) * Math.cos( y * w ) + Math.sin( y * w ) * Math.cos( z * w ) + Math.sin( z * w ) * Math.cos( x * w );
				g = Math.pow( ( Math.tanh( g ) + 1 ) * 0.5, 7 );
				pix[ y * NX + x ] = ( short ) ( g * 4000 );
			}
		return new ShortProcessor( NX, NY, pix, null );
	}
}
