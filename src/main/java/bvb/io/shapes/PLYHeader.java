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

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads the ASCII header of a PLY file (it is ASCII for binary PLYs too). **/
public class PLYHeader
{
	/** stop reading after this many bytes if there is still no end_header **/
	static final int MAX_HEADER_BYTES = 1 << 20;
	
	/** returns true if the PLY file has faces (element face N, N more than 0),
	 * i.e. it is a mesh. Returns false for point clouds / Gaussian splats 
	 * (vertices only) and for files that cannot be read as PLY. **/
	public static boolean hasFaces(final File file)
	{
		try (InputStream in = new BufferedInputStream(new FileInputStream(file)))
		{
			final StringBuilder lineBuilder = new StringBuilder();
			boolean bFirstLine = true;
			int nBytes = 0;
			int b;
			while ((b = in.read()) != -1 && nBytes < MAX_HEADER_BYTES)
			{
				nBytes++;
				final char c = (char) b;
				if (c == '\n')
				{
					final String line = lineBuilder.toString().trim();
					lineBuilder.setLength(0);
					if(bFirstLine)
					{
						if(!line.equals( "ply" ))
							return false;
						bFirstLine = false;
						continue;
					}
					final String [] tokens = line.split("\\s+");
					if(tokens.length >= 3 && tokens[0].equals( "element" ) && tokens[1].equals( "face" ))
					{
						return Long.parseLong( tokens[2] ) > 0;
					}
					if(line.equals( "end_header" ))
					{
						return false;
					}
				}
				else if (c != '\r')
				{
					lineBuilder.append(c);
				}
			}
		}
		catch ( IOException | NumberFormatException e )
		{
			System.err.println( "Cannot read PLY header of " + file.getPath() + ": " + e.toString() );
		}
		return false;
	}
}
