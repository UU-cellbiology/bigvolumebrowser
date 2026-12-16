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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.imglib2.RealInterval;
import net.imglib2.mesh.Mesh;
import net.imglib2.mesh.Meshes;

import bvb.core.BVBSettings;
import bvb.shapes.MeshShape;

/** Checks that ASCII and binary STL of the same object load the same way. Runs without a display. **/
public class STLImportTest
{
	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** cube from (-1,2,-3e-1) to (1.5,4,0.5), 12 triangles **/
	static final float [][] CUBE_CORNERS = {
			{ -1f, 2f, -0.3f }, { 1.5f, 2f, -0.3f }, { 1.5f, 4f, -0.3f }, { -1f, 4f, -0.3f },
			{ -1f, 2f, 0.5f }, { 1.5f, 2f, 0.5f }, { 1.5f, 4f, 0.5f }, { -1f, 4f, 0.5f } };

	static final int [][] CUBE_TRIANGLES = {
			{ 0, 2, 1 }, { 0, 3, 2 }, { 4, 5, 6 }, { 4, 6, 7 },
			{ 0, 1, 5 }, { 0, 5, 4 }, { 2, 3, 7 }, { 2, 7, 6 },
			{ 1, 2, 6 }, { 1, 6, 5 }, { 0, 4, 7 }, { 0, 7, 3 } };

	@BeforeClass
	public static void noDialogs()
	{
		System.setProperty( "java.awt.headless", "true" );
		BVBSettings.bShowMeshNormalsDialog = false;
	}

	static String num( final float v, final boolean bScientific )
	{
		return bScientific ? String.format( "%e", v ) : Float.toString( v );
	}

	/** ASCII STL with CRLF, tabs, extra spaces, mixed case keywords and scientific notation **/
	static String asciiCube()
	{
		final StringBuilder sb = new StringBuilder();
		sb.append( "solid  test cube with facet in its name \r\n" );
		for( int t = 0; t < CUBE_TRIANGLES.length; t++ )
		{
			final boolean bSci = ( t % 2 == 0 );
			sb.append( ( t == 3 ? "  FACET NORMAL " : "  facet normal " ) + num( 0f, bSci ) + " 0 \t" + num( 1f, bSci ) + "\r\n" );
			sb.append( "\touter loop\r\n" );
			for( int v = 0; v < 3; v++ )
			{
				final float [] c = CUBE_CORNERS[ CUBE_TRIANGLES[ t ][ v ] ];
				sb.append( "\t\tvertex   " + num( c[ 0 ], bSci ) + " " + num( c[ 1 ], !bSci ) + "\t" + num( c[ 2 ], bSci ) + "  \r\n" );
			}
			sb.append( "\tendloop\r\n  endfacet\r\n\r\n" );
		}
		sb.append( "endsolid test cube\r\n" );
		return sb.toString();
	}

	/** binary STL whose header starts with "solid" (as many exporters do) **/
	static byte[] binaryCube()
	{
		final ByteBuffer buf = ByteBuffer.allocate( 84 + 50 * CUBE_TRIANGLES.length ).order( ByteOrder.LITTLE_ENDIAN );
		final byte [] header = new byte[ 80 ];
		final byte [] sHeader = "solid cube exported as binary".getBytes( StandardCharsets.US_ASCII );
		System.arraycopy( sHeader, 0, header, 0, sHeader.length );
		buf.put( header );
		buf.putInt( CUBE_TRIANGLES.length );
		for( final int [] tri : CUBE_TRIANGLES )
		{
			buf.putFloat( 0f ).putFloat( 0f ).putFloat( 1f );
			for( final int v : tri )
			{
				buf.putFloat( CUBE_CORNERS[ v ][ 0 ] ).putFloat( CUBE_CORNERS[ v ][ 1 ] ).putFloat( CUBE_CORNERS[ v ][ 2 ] );
			}
			buf.putShort( ( short ) 0 );
		}
		return buf.array();
	}

	File write( final String sName, final byte [] data ) throws IOException
	{
		final File f = tmp.newFile( sName );
		Files.write( f.toPath(), data );
		return f;
	}

	static void assertSameBox( final RealInterval expected, final RealInterval actual )
	{
		assertArrayEquals( expected.minAsDoubleArray(), actual.minAsDoubleArray(), 0.0 );
		assertArrayEquals( expected.maxAsDoubleArray(), actual.maxAsDoubleArray(), 0.0 );
	}

	@Test
	public void detection() throws IOException
	{
		final byte [] ascii = asciiCube().getBytes( StandardCharsets.US_ASCII );
		final byte [] binary = binaryCube();
		assertFalse( STLImport.isBinarySTL( ascii ) );
		assertTrue( STLImport.isASCIISTL( ascii ) );
		assertTrue( STLImport.isBinarySTL( binary ) );
	}

	@Test
	public void rawMeshesAreIdentical() throws IOException
	{
		final Mesh ascii = STLImport.open( write( "ascii.stl", asciiCube().getBytes( StandardCharsets.US_ASCII ) ).getPath() );
		final Mesh binary = STLImport.open( write( "binary.stl", binaryCube() ).getPath() );
		assertEquals( CUBE_TRIANGLES.length, binary.triangles().size() );
		assertEquals( binary.triangles().size(), ascii.triangles().size() );
		assertEquals( binary.vertices().size(), ascii.vertices().size() );
		for( long i = 0; i < binary.vertices().size(); i++ )
		{
			assertEquals( binary.vertices().xf( i ), ascii.vertices().xf( i ), 0f );
			assertEquals( binary.vertices().yf( i ), ascii.vertices().yf( i ), 0f );
			assertEquals( binary.vertices().zf( i ), ascii.vertices().zf( i ), 0f );
		}
		for( long i = 0; i < binary.triangles().size(); i++ )
		{
			assertEquals( binary.triangles().nzf( i ), ascii.triangles().nzf( i ), 0f );
		}
	}

	@Test
	public void sameBoundingBoxThroughMeshShapeBothNormalModes() throws IOException
	{
		final String sAscii = write( "ascii.stl", asciiCube().getBytes( StandardCharsets.US_ASCII ) ).getPath();
		final String sBinary = write( "binary.STL", binaryCube() ).getPath();
		//0 = use all vertices, 1 = remove duplicate vertices
		for( int nMethod = 0; nMethod < 2; nMethod++ )
		{
			ij.Prefs.set( "BVB.nMeshNormalsCalculation", nMethod );
			ij.Prefs.set( "BVB.nMeshFilterPrecision", 3 );
			final Mesh asciiMesh = MeshShape.loadMeshFromFile( sAscii );
			final Mesh binaryMesh = MeshShape.loadMeshFromFile( sBinary );
			assertNotNull( asciiMesh );
			assertNotNull( binaryMesh );
			assertEquals( binaryMesh.vertices().size(), asciiMesh.vertices().size() );
			assertEquals( binaryMesh.triangles().size(), asciiMesh.triangles().size() );
			assertEquals( nMethod == 0 ? 36 : 8, asciiMesh.vertices().size() );
			assertSameBox( Meshes.boundingBox( binaryMesh ), Meshes.boundingBox( asciiMesh ) );
		}
		final MeshShape asciiShape = new MeshShape( sAscii );
		final MeshShape binaryShape = new MeshShape( sBinary );
		assertNotNull( asciiShape.boundingBoxNotTransformed() );
		assertNotNull( binaryShape.boundingBoxNotTransformed() );
		assertSameBox( binaryShape.boundingBoxNotTransformed(), asciiShape.boundingBoxNotTransformed() );
		assertArrayEquals( new double[] { -1, 2, -0.3f }, asciiShape.boundingBoxNotTransformed().minAsDoubleArray(), 0.0 );
		assertArrayEquals( new double[] { 1.5, 4, 0.5f }, asciiShape.boundingBoxNotTransformed().maxAsDoubleArray(), 0.0 );
	}

	@Test
	public void quadFacetIsSplitIntoTwoTriangles() throws IOException
	{
		final String sQuad = "solid q\nfacet normal 0 0 1\nouter loop\nvertex 0 0 0\nvertex 1 0 0\nvertex 1 1 0\nvertex 0 1 0\nendloop\nendfacet\nendsolid q\n";
		final Mesh mesh = STLImport.open( write( "quad.stl", sQuad.getBytes( StandardCharsets.US_ASCII ) ).getPath() );
		assertEquals( 2, mesh.triangles().size() );
	}

	@Test( expected = IOException.class )
	public void brokenNumberIsReported() throws IOException
	{
		final String sBad = "solid b\nfacet normal 0 0 1\nouter loop\nvertex 0 0 0\nvertex 1 abc 0\nvertex 1 1 0\nendloop\nendfacet\nendsolid b\n";
		STLImport.open( write( "bad.stl", sBad.getBytes( StandardCharsets.US_ASCII ) ).getPath() );
	}

	@Test
	public void corruptBinaryGivesNoMeshInsteadOfCrash() throws IOException
	{
		final byte [] binary = binaryCube();
		final byte [] truncated = new byte[ binary.length - 7 ];
		System.arraycopy( binary, 0, truncated, 0, truncated.length );
		//header begins with "solid" but the rest is binary: must not be read as ASCII, must not throw
		final Mesh mesh = MeshShape.loadMeshFromFile( write( "trunc.stl", truncated ).getPath() );
		assertTrue( mesh == null || mesh.vertices().size() == 0 );
	}
}
