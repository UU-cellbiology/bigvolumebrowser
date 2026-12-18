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
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import bvb.shapes.SkeletonData;

/**
 * Reads SWC files (neuron morphology) into {@link SkeletonData}.
 * <p>
 * Each line is {@code id type x y z radius parentId}; lines starting with # are comments,
 * extra columns are ignored, and lines can come in any order.
 * The tree is split into branches (unbranched runs of nodes) at forks and 
 * where the SWC type changes, as SNT does. Each branch keeps its SWC type,
 * a branch starting at a fork refers to its parent branch and node.
 */
public class SWCImport
{
	/** color branches by SWC type (see {@link SkeletonData#typeColor(int)}), otherwise no colors **/
	public boolean bColorByType = true;
	
	private final List<String> warnings = new ArrayList<>();
	
	/** problems found during the last read (skipped lines, bad parents...) **/
	public List<String> getWarnings()
	{
		return Collections.unmodifiableList( warnings );
	}
	
	/** reads a file with type colors **/
	public static SkeletonData open(final String sFilename) throws IOException
	{
		return new SWCImport().read( sFilename );
	}
	
	public SkeletonData read(final String sFilename) throws IOException
	{
		try (BufferedReader br = Files.newBufferedReader( Paths.get( sFilename ), StandardCharsets.UTF_8 ))
		{
			return read(br);
		}
		catch ( java.nio.charset.MalformedInputException e )
		{
			//not UTF-8, read as Latin-1 (only comments can have such characters)
			try (BufferedReader br = Files.newBufferedReader( Paths.get( sFilename ), StandardCharsets.ISO_8859_1 ))
			{
				return read(br);
			}
		}
	}
	
	public SkeletonData read(final Reader reader) throws IOException
	{
		warnings.clear();
		final BufferedReader br = reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader(reader);
		
		//nodes in file order
		final ArrayList<long[]> ids = new ArrayList<>(); // {id, parentId}
		final ArrayList<double[]> values = new ArrayList<>(); // {x, y, z, r}
		final ArrayList<Integer> types = new ArrayList<>();
		final HashMap<Long, Integer> idToIndex = new HashMap<>();
		
		String line;
		int nLine = 0;
		while((line = br.readLine()) != null)
		{
			nLine++;
			line = line.trim();
			if(line.isEmpty() || line.startsWith( "#" ))
				continue;
			final int nComment = line.indexOf( '#' );
			if(nComment > 0)
				line = line.substring( 0, nComment ).trim();
			final String[] tok = line.split( "[\\s,]+" );
			if(tok.length < 7)
			{
				warn( "line " + nLine + ": expected 7 columns, got " + tok.length + ", skipped." );
				continue;
			}
			try
			{
				final long id = parseLong( tok[0] );
				final int type = (int) parseLong( tok[1] );
				final double x = Double.parseDouble( tok[2] );
				final double y = Double.parseDouble( tok[3] );
				final double z = Double.parseDouble( tok[4] );
				final double r = Double.parseDouble( tok[5] );
				final long parent = parseLong( tok[6] );
				if(!Double.isFinite( x ) || !Double.isFinite( y ) || !Double.isFinite( z ))
				{
					warn( "line " + nLine + ": coordinates are not finite, skipped." );
					continue;
				}
				if(idToIndex.containsKey( id ))
				{
					warn( "line " + nLine + ": node id " + id + " repeats, skipped." );
					continue;
				}
				idToIndex.put( id, ids.size() );
				ids.add( new long[] {id, parent} );
				values.add( new double[] {x, y, z, Double.isFinite( r ) ? r : 0.0} );
				types.add( type );
			}
			catch ( NumberFormatException e )
			{
				warn( "line " + nLine + ": cannot read numbers, skipped." );
			}
		}
		
		final int nNodes = ids.size();
		//parent index (-1 for roots) and children lists
		final int[] parentIndex = new int[nNodes];
		final int[] nChildren = new int[nNodes];
		for(int i = 0; i < nNodes; i++)
		{
			final long parent = ids.get( i )[1];
			parentIndex[i] = -1;
			//negative parent is a root (-1 by the standard)
			if(parent >= 0)
			{
				final Integer pi = idToIndex.get( parent );
				if(pi == null)
				{
					//some writers use 0 for roots when ids start at 1
					if(parent != 0)
					{
						warn( "node " + ids.get( i )[0] + ": parent " + parent + " not found, starting a new tree there." );
					}
				}
				else if(pi == i)
				{
					warn( "node " + ids.get( i )[0] + " is its own parent, starting a new tree there." );
				}
				else
				{
					parentIndex[i] = pi;
					nChildren[pi]++;
				}
			}
		}
		//children in file order, compact arrays
		final int[] childStart = new int[nNodes + 1];
		for(int i = 0; i < nNodes; i++)
			childStart[i + 1] = childStart[i] + nChildren[i];
		final int[] children = new int[childStart[nNodes]];
		final int[] fill = new int[nNodes];
		for(int i = 0; i < nNodes; i++)
		{
			final int p = parentIndex[i];
			if(p >= 0)
			{
				children[childStart[p] + fill[p]] = i;
				fill[p]++;
			}
		}
		
		final SkeletonData data = new SkeletonData();
		final boolean[] visited = new boolean[nNodes];
		//pending branch starts: {first node, parent branch id, node index in parent branch}
		final ArrayDeque<int[]> starts = new ArrayDeque<>();
		final int[] nextBranchId = new int[] {0};
		
		for(int i = 0; i < nNodes; i++)
		{
			if(parentIndex[i] < 0)
			{
				starts.push( new int[] {i, SkeletonData.NO_PARENT, 0} );
				buildBranches( data, starts, values, types, children, childStart, visited, nextBranchId );
			}
		}
		int nUnreached = 0;
		for(int i = 0; i < nNodes; i++)
		{
			if(!visited[i])
				nUnreached++;
		}
		if(nUnreached > 0)
		{
			warn( nUnreached + " nodes are in parent loops (not connected to a root), skipped." );
		}
		return data;
	}
	
	private void buildBranches(final SkeletonData data, final ArrayDeque<int[]> starts, 
			final ArrayList<double[]> values, final ArrayList<Integer> types,
			final int[] children, final int[] childStart, final boolean[] visited, final int[] nextBranchId)
	{
		final ArrayList<Integer> run = new ArrayList<>();
		while(!starts.isEmpty())
		{
			final int[] start = starts.pop();
			run.clear();
			int node = start[0];
			final int type = types.get( node );
			//follow single children of the same type
			while(true)
			{
				run.add( node );
				visited[node] = true;
				final int nCh = childStart[node + 1] - childStart[node];
				if(nCh != 1)
					break;
				final int next = children[childStart[node]];
				if(visited[next] || types.get( next ) != type)
					break;
				node = next;
			}
			final int id = nextBranchId[0]++;
			final int n = run.size();
			final double[] xyz = new double[n * 3];
			final double[] rad = new double[n];
			for(int k = 0; k < n; k++)
			{
				final double[] v = values.get( run.get( k ) );
				xyz[k * 3] = v[0];
				xyz[k * 3 + 1] = v[1];
				xyz[k * 3 + 2] = v[2];
				rad[k] = v[3];
			}
			final int[] argb = bColorByType ? new int[] {SkeletonData.typeColor( type )} : null;
			data.addBranch( id, xyz, rad, argb, start[1], start[2], type );
			
			//children of the last node start new branches
			//(pushed in reverse to keep file order when popping)
			final int last = run.get( n - 1 );
			for(int c = childStart[last + 1] - 1; c >= childStart[last]; c--)
			{
				final int child = children[c];
				if(!visited[child])
				{
					starts.push( new int[] {child, id, n - 1} );
				}
			}
		}
	}
	
	/** ids are integers, but some writers save them as "12.0" **/
	private static long parseLong(final String s)
	{
		try
		{
			return Long.parseLong( s );
		}
		catch ( NumberFormatException e )
		{
			final double d = Double.parseDouble( s );
			if(d != Math.rint( d ))
				throw e;
			return (long) d;
		}
	}
	
	private void warn(final String s)
	{
		if(warnings.size() < 1000)
			warnings.add( s );
	}
}
