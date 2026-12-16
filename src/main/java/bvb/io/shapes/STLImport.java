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
package bvb.io.shapes;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;

import net.imglib2.mesh.Mesh;
import net.imglib2.mesh.impl.naive.NaiveFloatMesh;
import net.imglib2.mesh.io.stl.STLMeshIO;

/**
 * Reads binary and ASCII STL files.
 * Binary files are passed to imglib2-mesh {@link STLMeshIO},
 * ASCII files are parsed here into the same mesh type
 * ({@link NaiveFloatMesh}, one triangle per facet with the facet normal),
 * so both formats go through the same post-processing afterwards.
 */
public class STLImport
{
	/** size of the binary STL header **/
	static final int BINARY_HEADER_BYTES = 80;

	/** header + uint32 triangle count **/
	static final int BINARY_FACET_START = 84;

	/** bytes per triangle in a binary STL **/
	static final int BINARY_FACET_BYTES = 50;

	/** how many bytes from the start to inspect when guessing ASCII **/
	static final int ASCII_PROBE_BYTES = 1024;

	public static Mesh open( final String sFilename ) throws IOException
	{
		final byte[] data = Files.readAllBytes( Paths.get( sFilename ) );
		final Mesh mesh = new NaiveFloatMesh();
		if( !isBinarySTL( data ) && isASCIISTL( data ) )
		{
			readASCII( mesh, data );
		}
		else
		{
			STLMeshIO.read( mesh, data );
		}
		return mesh;
	}

	/** A binary STL is exactly 84 + 50 * (triangle count at byte 80) bytes long. **/
	public static boolean isBinarySTL( final byte[] data )
	{
		if( data.length < BINARY_FACET_START )
			return false;
		final long nFacets = ByteBuffer.wrap( data ).order( ByteOrder.LITTLE_ENDIAN ).getInt( BINARY_HEADER_BYTES ) & 0xFFFFFFFFL;
		return BINARY_FACET_START + BINARY_FACET_BYTES * nFacets == data.length;
	}

	/** Text at the start of the file that begins with "solid" or contains a "facet" keyword. **/
	public static boolean isASCIISTL( final byte[] data )
	{
		final int nProbe = Math.min( data.length, ASCII_PROBE_BYTES );
		for( int i = 0; i < nProbe; i++ )
		{
			final int b = data[ i ] & 0xFF;
			//binary data (control characters other than whitespace)
			if( b < 0x20 && b != '\n' && b != '\r' && b != '\t' && b != '\f' )
				return false;
		}
		final String sStart = new String( data, 0, nProbe, StandardCharsets.ISO_8859_1 ).toLowerCase( Locale.ROOT );
		//skip a possible UTF-8 BOM
		final String sTrimmed = sStart.replace( "ï»¿", "" ).trim();
		return sTrimmed.startsWith( "solid" ) || sTrimmed.contains( "facet" );
	}

	/**
	 * Parses ASCII STL:
	 * <pre>
	 * solid name
	 *   facet normal nx ny nz
	 *     outer loop
	 *       vertex x y z
	 *       vertex x y z
	 *       vertex x y z
	 *     endloop
	 *   endfacet
	 * endsolid name
	 * </pre>
	 * Keywords are case-insensitive, any whitespace and line endings are accepted,
	 * several solids in one file are read into one mesh.
	 * Loops with more than three vertices are split into a triangle fan.
	 */
	public static void readASCII( final Mesh mesh, final byte[] data ) throws IOException
	{
		final float [] normal = new float[ 3 ];
		float [] loop = new float[ 9 ];
		int nLoopVertices = 0;
		boolean bInFacet = false;
		int nLine = 0;

		try (BufferedReader reader = new BufferedReader( new InputStreamReader( new ByteArrayInputStream( data ), StandardCharsets.ISO_8859_1 ) ))
		{
			String sLine;
			while( ( sLine = reader.readLine() ) != null )
			{
				nLine++;
				final String sTrimmed = sLine.trim();
				if( sTrimmed.isEmpty() )
					continue;
				final String [] tokens = sTrimmed.split( "\\s+" );
				final String sKeyword = tokens[ 0 ].toLowerCase( Locale.ROOT );
				switch( sKeyword )
				{
				case "facet":
					bInFacet = true;
					nLoopVertices = 0;
					normal[ 0 ] = 0f;
					normal[ 1 ] = 0f;
					normal[ 2 ] = 0f;
					if( tokens.length >= 5 && tokens[ 1 ].equalsIgnoreCase( "normal" ) )
					{
						for( int d = 0; d < 3; d++ )
						{
							normal[ d ] = parseFloat( tokens[ d + 2 ], nLine );
						}
					}
					break;
				case "vertex":
					if( !bInFacet )
						throw new IOException( "STL line " + nLine + ": vertex outside of a facet." );
					if( tokens.length < 4 )
						throw new IOException( "STL line " + nLine + ": vertex needs three coordinates." );
					if( 3 * ( nLoopVertices + 1 ) > loop.length )
					{
						final float [] grown = new float[ loop.length * 2 ];
						System.arraycopy( loop, 0, grown, 0, loop.length );
						loop = grown;
					}
					for( int d = 0; d < 3; d++ )
					{
						loop[ 3 * nLoopVertices + d ] = parseFloat( tokens[ d + 1 ], nLine );
					}
					nLoopVertices++;
					break;
				case "endfacet":
					if( !bInFacet )
						throw new IOException( "STL line " + nLine + ": endfacet without facet." );
					if( nLoopVertices < 3 )
						throw new IOException( "STL line " + nLine + ": facet with less than three vertices." );
					//triangle fan, just one triangle in a normal STL
					for( int v = 1; v < nLoopVertices - 1; v++ )
					{
						final int i1 = 3 * v;
						final int i2 = 3 * ( v + 1 );
						mesh.triangles().addf(
								loop[ 0 ], loop[ 1 ], loop[ 2 ],
								loop[ i1 ], loop[ i1 + 1 ], loop[ i1 + 2 ],
								loop[ i2 ], loop[ i2 + 1 ], loop[ i2 + 2 ],
								normal[ 0 ], normal[ 1 ], normal[ 2 ] );
					}
					bInFacet = false;
					break;
				//structural keywords, nothing to do
				case "solid":
				case "endsolid":
				case "outer":
				case "endloop":
					break;
				default:
					//some writers add extra lines (colors etc), skip them
					break;
				}
			}
		}
		if( bInFacet )
			throw new IOException( "STL file ended inside a facet (line " + nLine + ")." );
	}

	static float parseFloat( final String sValue, final int nLine ) throws IOException
	{
		try
		{
			return Float.parseFloat( sValue );
		}
		catch( NumberFormatException e )
		{
			throw new IOException( "STL line " + nLine + ": cannot read number \"" + sValue + "\"." );
		}
	}
}
