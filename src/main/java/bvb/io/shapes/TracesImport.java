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

import java.awt.Color;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import ij.plugin.Colors;

import bvb.shapes.SkeletonData;

/**
 * Reads SNT ".traces" files (XML, plain or gzipped) into {@link SkeletonData}, 
 * one skeleton per frame (time point). It does not use any SNT code.
 * <p>
 * Each SNT path becomes one branch with the same id. Coordinates are the calibrated
 * ones ({@code xd, yd, zd}), or pixel coordinates times the sample spacing for old files.
 * A path that starts on another path (startson) is attached to the nearest node 
 * of that path at its branch point. Where a path has a fitted version in use 
 * (usefitted="true"), the fitted nodes are shown in its place. Fills are ignored.
 */
public class TracesImport
{
	/** paths without their own color get the color of their SWC type, otherwise no color **/
	public boolean bColorByType = true;
	
	private final List<String> warnings = new ArrayList<>();
	
	private String units = "";
	
	private final Map<Integer, String> names = new HashMap<>();
	
	/** one SNT path as read from the file **/
	static final class PathRecord
	{
		int id;
		int swcType = SkeletonData.TYPE_UNDEFINED;
		Integer argb = null;
		int frame = 1;
		String name = "";
		Integer startsOn = null;
		double[] startPoint = null;
		Integer startsIndex = null;
		Integer endsOn = null;
		double[] endPoint = null;
		Integer endsIndex = null;
		Integer fitted = null;
		Integer fittedVersionOf = null;
		boolean useFitted = false;
		final DoubleList xyz = new DoubleList();
		final DoubleList radius = new DoubleList();
		boolean hasRadii = false;
		
		int size()
		{
			return xyz.size / 3;
		}
	}
	
	/** problems found during the last read **/
	public List<String> getWarnings()
	{
		return Collections.unmodifiableList( warnings );
	}
	
	/** names of the paths of the last read file, by branch (path) id **/
	public Map<Integer, String> getBranchNames()
	{
		return Collections.unmodifiableMap( names );
	}
	
	/** spacing units of the file (for example µm) **/
	public String getUnits()
	{
		return units;
	}
	
	/** reads a file, returns skeletons by SNT frame (starting at 1) **/
	public TreeMap<Integer, SkeletonData> read(final String sFilename) throws IOException
	{
		try (InputStream in = new BufferedInputStream( Files.newInputStream( Paths.get( sFilename ) ) ))
		{
			return read( in );
		}
	}
	
	/** reads plain or gzipped .traces XML, returns skeletons by SNT frame (starting at 1) **/
	public TreeMap<Integer, SkeletonData> read(final InputStream input) throws IOException
	{
		warnings.clear();
		names.clear();
		units = "";
		final InputStream in = input.markSupported() ? input : new BufferedInputStream( input );
		//gzip magic number
		in.mark( 2 );
		final int b0 = in.read();
		final int b1 = in.read();
		in.reset();
		final InputStream xml = (b0 == 0x1f && b1 == 0x8b) ? new GZIPInputStream( in ) : in;
		
		final LinkedHashMap<Integer, PathRecord> paths = parse( xml );
		return buildSkeletons( paths );
	}
	
	private LinkedHashMap<Integer, PathRecord> parse(final InputStream xml) throws IOException
	{
		final LinkedHashMap<Integer, PathRecord> paths = new LinkedHashMap<>();
		final double[] spacing = new double[] {1.0, 1.0, 1.0};
		try
		{
			final SAXParserFactory factory = SAXParserFactory.newInstance();
			factory.setValidating( false );
			//the file has an inline DTD, never fetch anything external
			factory.setFeature( "http://xml.org/sax/features/external-general-entities", false );
			factory.setFeature( "http://xml.org/sax/features/external-parameter-entities", false );
			factory.setFeature( "http://apache.org/xml/features/nonvalidating/load-external-dtd", false );
			final SAXParser parser = factory.newSAXParser();
			parser.parse( new InputSource( xml ), new DefaultHandler()
			{
				PathRecord current = null;
				
				@Override
				public void startElement( final String uri, final String localName, final String qName, final Attributes a )
				{
					switch(qName)
					{
					case "samplespacing":
						spacing[0] = parseDouble( a.getValue( "x" ), 1.0 );
						spacing[1] = parseDouble( a.getValue( "y" ), 1.0 );
						spacing[2] = parseDouble( a.getValue( "z" ), 1.0 );
						if(a.getValue( "units" ) != null)
							units = a.getValue( "units" );
						break;
					case "path":
						current = readPath( a );
						if(current != null)
						{
							if(paths.containsKey( current.id ))
							{
								warn( "more than one path with id " + current.id + ", the later one is skipped." );
								current = null;
							}
							else
							{
								paths.put( current.id, current );
							}
						}
						break;
					case "point":
						if(current != null)
							readPoint( current, a, spacing );
						break;
					default:
						break;
					}
				}
				
				@Override
				public void endElement( final String uri, final String localName, final String qName )
				{
					if("path".equals( qName ))
						current = null;
				}
			});
		}
		catch ( ParserConfigurationException | SAXException e )
		{
			throw new IOException( "Not a valid .traces file: " + e.getMessage(), e );
		}
		return paths;
	}
	
	private PathRecord readPath(final Attributes a)
	{
		final PathRecord p = new PathRecord();
		final Integer id = parseInt( a.getValue( "id" ) );
		if(id == null)
		{
			warn( "path without a valid id, skipped." );
			return null;
		}
		p.id = id;
		final Integer type = parseInt( a.getValue( "swctype" ) );
		if(type != null)
			p.swcType = type;
		p.argb = parseColor( a.getValue( "color" ), p.id );
		final Integer frame = parseInt( a.getValue( "frame" ) );
		if(frame != null)
			p.frame = frame;
		if(a.getValue( "name" ) != null)
			p.name = a.getValue( "name" );
		p.startsOn = parseInt( a.getValue( "startson" ) );
		p.startsIndex = parseInt( a.getValue( "startsindex" ) );
		//SNT writes startx/y/z, its DTD says startsx/y/z: accept both
		p.startPoint = parsePoint( a, "startsx", "startsy", "startsz" );
		if(p.startPoint == null)
			p.startPoint = parsePoint( a, "startx", "starty", "startz" );
		p.endsOn = parseInt( a.getValue( "endson" ) );
		p.endsIndex = parseInt( a.getValue( "endsindex" ) );
		p.endPoint = parsePoint( a, "endsx", "endsy", "endsz" );
		if(p.endPoint == null)
			p.endPoint = parsePoint( a, "endx", "endy", "endz" );
		p.fitted = parseInt( a.getValue( "fitted" ) );
		p.fittedVersionOf = parseInt( a.getValue( "fittedversionof" ) );
		p.useFitted = "true".equals( a.getValue( "usefitted" ) );
		return p;
	}
	
	private void readPoint(final PathRecord p, final Attributes a, final double[] spacing)
	{
		double[] pos = parsePoint( a, "xd", "yd", "zd" );
		if(pos == null)
		{
			final double[] pix = parsePoint( a, "x", "y", "z" );
			if(pix == null)
			{
				warn( "path " + p.id + ": point without coordinates, skipped." );
				return;
			}
			pos = new double[] {pix[0] * spacing[0], pix[1] * spacing[1], pix[2] * spacing[2]};
		}
		p.xyz.add( pos[0] );
		p.xyz.add( pos[1] );
		p.xyz.add( pos[2] );
		final double r = parseDouble( a.getValue( "r" ), Double.NaN );
		if(!Double.isNaN( r ))
			p.hasRadii = true;
		p.radius.add( Double.isNaN( r ) ? 0.0 : r );
	}
	
	private TreeMap<Integer, SkeletonData> buildSkeletons(final LinkedHashMap<Integer, PathRecord> paths)
	{
		//old files: a path joined at its end is reversed and joined at its start (as SNT does)
		for(final PathRecord p : paths.values())
		{
			if(p.endsOn == null)
				continue;
			if(p.startsOn != null)
			{
				warn( "path " + p.id + " joins other paths at both ends, the end join is ignored." );
				continue;
			}
			reverse( p );
			p.startsOn = p.endsOn;
			p.startPoint = p.endPoint;
			p.startsIndex = p.endsIndex;
			p.endsOn = null;
		}
		
		//nodes to show for each path: the fitted version when it is in use
		final Map<Integer, PathRecord> shown = new HashMap<>();
		for(final PathRecord p : paths.values())
		{
			if(p.fittedVersionOf != null && paths.containsKey( p.fittedVersionOf ))
				continue; // a fit, shown through its original path
			PathRecord nodes = p;
			if(p.useFitted && p.fitted != null)
			{
				final PathRecord fit = paths.get( p.fitted );
				if(fit == null)
					warn( "path " + p.id + ": fitted path " + p.fitted + " not found, the original is shown." );
				else if(fit.size() > 0)
					nodes = fit;
			}
			if(nodes.size() == 0)
			{
				warn( "path " + p.id + " has no points, skipped." );
				continue;
			}
			shown.put( p.id, nodes );
		}
		
		final TreeMap<Integer, SkeletonData> out = new TreeMap<>();
		for(final PathRecord p : paths.values())
		{
			final PathRecord nodes = shown.get( p.id );
			if(nodes == null)
				continue;
			
			int parentId = SkeletonData.NO_PARENT;
			int parentNode = 0;
			if(p.startsOn != null)
			{
				final PathRecord parent = paths.get( p.startsOn );
				final PathRecord parentNodes = shown.get( p.startsOn );
				if(parent == null || parentNodes == null)
				{
					warn( "path " + p.id + ": starts on path " + p.startsOn + ", which is missing or empty." );
				}
				else if(parent.frame != p.frame)
				{
					warn( "path " + p.id + ": starts on path " + p.startsOn + " of another frame, not joined." );
				}
				else
				{
					double[] join = p.startPoint;
					//older files: index on the parent path as saved (not fitted)
					if(join == null && p.startsIndex != null && p.startsIndex >= 0 && p.startsIndex < parent.size())
					{
						join = parent.xyz.get3( p.startsIndex );
					}
					if(join == null)
					{
						warn( "path " + p.id + ": no branch point on path " + p.startsOn + ", not joined." );
					}
					else
					{
						parentId = p.startsOn;
						parentNode = nearestNode( parentNodes, join );
					}
				}
			}
			
			Integer argb = p.argb;
			if(argb == null && bColorByType)
				argb = SkeletonData.typeColor( p.swcType );
			
			if(!p.name.isEmpty())
				names.put( p.id, p.name );
			final SkeletonData data = out.computeIfAbsent( p.frame, f -> new SkeletonData() );
			data.addBranch( p.id, 
					nodes.xyz.toArray(), 
					nodes.hasRadii ? nodes.radius.toArray() : null, 
					argb == null ? null : new int[] {argb}, 
					parentId, parentNode, p.swcType );
		}
		return out;
	}
	
	static int nearestNode(final PathRecord p, final double[] point)
	{
		int best = 0;
		double bestD = Double.MAX_VALUE;
		for(int i = 0; i < p.size(); i++)
		{
			double d = 0;
			for(int k = 0; k < 3; k++)
			{
				final double v = p.xyz.data[i * 3 + k] - point[k];
				d += v * v;
			}
			if(d < bestD)
			{
				bestD = d;
				best = i;
			}
		}
		return best;
	}
	
	private static void reverse(final PathRecord p)
	{
		final int n = p.size();
		for(int i = 0; i < n / 2; i++)
		{
			final int j = n - 1 - i;
			for(int k = 0; k < 3; k++)
			{
				final double t = p.xyz.data[i * 3 + k];
				p.xyz.data[i * 3 + k] = p.xyz.data[j * 3 + k];
				p.xyz.data[j * 3 + k] = t;
			}
			final double t = p.radius.data[i];
			p.radius.data[i] = p.radius.data[j];
			p.radius.data[j] = t;
		}
	}
	
	/** SNT colors: #rrggbb or #rrggbbaa, older files may have color names **/
	private Integer parseColor(final String s, final int pathId)
	{
		if(s == null)
			return null;
		final String c = s.trim();
		if(c.isEmpty() || c.equalsIgnoreCase( "none" ) || c.equalsIgnoreCase( "null color" ))
			return null;
		final String hex = c.startsWith( "#" ) ? c.substring( 1 ) : c;
		if(hex.matches( "[0-9a-fA-F]{6}([0-9a-fA-F]{2})?" ))
		{
			final int rgb = Integer.parseInt( hex.substring( 0, 6 ), 16 );
			final int alpha = hex.length() == 8 ? Integer.parseInt( hex.substring( 6, 8 ), 16 ) : 255;
			return ( alpha << 24 ) | rgb;
		}
		final Color named = Colors.getColor( c, null );
		if(named != null)
			return named.getRGB();
		warn( "path " + pathId + ": cannot read color '" + s + "', ignored." );
		return null;
	}
	
	private static double[] parsePoint(final Attributes a, final String kx, final String ky, final String kz)
	{
		final String x = a.getValue( kx );
		final String y = a.getValue( ky );
		final String z = a.getValue( kz );
		if(x == null || y == null || z == null)
			return null;
		final double[] out = new double[] {parseDouble( x, Double.NaN ), parseDouble( y, Double.NaN ), parseDouble( z, Double.NaN )};
		for(final double v : out)
		{
			if(!Double.isFinite( v ))
				return null;
		}
		return out;
	}
	
	private static double parseDouble(final String s, final double def)
	{
		if(s == null)
			return def;
		try
		{
			return Double.parseDouble( s.trim() );
		}
		catch ( NumberFormatException e )
		{
			return def;
		}
	}
	
	private static Integer parseInt(final String s)
	{
		if(s == null)
			return null;
		try
		{
			return Integer.valueOf( s.trim() );
		}
		catch ( NumberFormatException e )
		{
			return null;
		}
	}
	
	private void warn(final String s)
	{
		if(warnings.size() < 1000)
			warnings.add( s );
	}
	
	/** growable array of doubles **/
	static final class DoubleList
	{
		double[] data = new double[48];
		int size = 0;
		
		void add(final double v)
		{
			if(size == data.length)
				data = Arrays.copyOf( data, data.length * 2 );
			data[size++] = v;
		}
		
		double[] get3(final int node)
		{
			return new double[] {data[node * 3], data[node * 3 + 1], data[node * 3 + 2]};
		}
		
		double[] toArray()
		{
			return Arrays.copyOf( data, size );
		}
	}
}
