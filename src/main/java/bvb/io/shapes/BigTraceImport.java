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
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import bvb.shapes.SkeletonData;

/**
 * Reads ROIs saved or exported by BigTrace into {@link SkeletonData}, 
 * one skeleton per time point (keys start at 0, as in BigTrace and BVB).
 * Two formats are recognized by their first line:
 * <ul>
 * <li>BigTrace ROIs file ("Save ROIs", *_btrois.csv): raw traces in voxel units, 
 * scaled by the voxel size in the file. Each ROI keeps its line (or point) color and thickness.
 * LineTrace ROIs are smoothed as BigTrace shows them, if the file's "ROI Shape Interpolation"
 * is smooth or spline (see {@link #bSmooth}). Polylines are straight, points become spheres.
 * Plane and Box ROIs are skipped.</li>
 * <li>Interpolated traces CSV ("Export interpolated traces CSV"): resampled curves 
 * in calibrated units with radii. There are no colors; with more than one 
 * ROI group, ROIs are colored by group.</li>
 * </ul>
 * BigTrace ROIs are not connected, so each ROI is a separate branch (id = ROI number).
 */
public class BigTraceImport
{
	public static final int FORMAT_UNKNOWN = 0, FORMAT_ROIS = 1, FORMAT_INTERPOLATED = 2;
	
	/** smooth raw LineTrace ROIs like BigTrace does (when the file says smooth or spline) **/
	public boolean bSmooth = true;
	
	private final List<String> warnings = new ArrayList<>();
	
	private String units = "";
	
	private int format = FORMAT_UNKNOWN;
	
	private final Map<Integer, String> names = new HashMap<>();
	
	/** problems found during the last read **/
	public List<String> getWarnings()
	{
		return Collections.unmodifiableList( warnings );
	}
	
	/** spatial units of the last read file (empty if not stored) **/
	public String getUnits()
	{
		return units;
	}
	
	/** ROI names of the last read file, by branch id (ROI number) **/
	public Map<Integer, String> getBranchNames()
	{
		return Collections.unmodifiableMap( names );
	}
	
	/** format of the last read file **/
	public int getFormat()
	{
		return format;
	}
	
	/** returns the BigTrace format of the file by its first line, or FORMAT_UNKNOWN **/
	public static int detectFormat(final File file)
	{
		try (BufferedReader br = Files.newBufferedReader( file.toPath(), StandardCharsets.ISO_8859_1 ))
		{
			return detectFormat( br.readLine() );
		}
		catch ( IOException e )
		{
			return FORMAT_UNKNOWN;
		}
	}
	
	/** returns the BigTrace format by the first line of a file, or FORMAT_UNKNOWN **/
	public static int detectFormat(final String firstLine)
	{
		if(firstLine == null)
			return FORMAT_UNKNOWN;
		final String s = firstLine.startsWith( "﻿" ) ? firstLine.substring( 1 ) : firstLine;
		if(s.startsWith( "BigTrace_groups," ) || s.startsWith( "BigTrace_ROIs," ))
			return FORMAT_ROIS;
		if(s.replace( " ", "" ).startsWith( "ROI_Number,X_coord,Y_coord,Z_coord" ))
			return FORMAT_INTERPOLATED;
		return FORMAT_UNKNOWN;
	}
	
	/** reads a file, returns skeletons by time point (starting at 0) **/
	public TreeMap<Integer, SkeletonData> read(final String sFilename) throws IOException
	{
		String text;
		try
		{
			text = new String( Files.readAllBytes( Paths.get( sFilename ) ), StandardCharsets.UTF_8 );
			if(text.indexOf( '�' ) >= 0)
				throw new MalformedInputException( 0 );
		}
		catch ( MalformedInputException e )
		{
			//BigTrace writes in the platform charset, only names can be affected
			text = new String( Files.readAllBytes( Paths.get( sFilename ) ), StandardCharsets.ISO_8859_1 );
		}
		return read( new StringReader( text ) );
	}
	
	/** reads either format, returns skeletons by time point (starting at 0) **/
	public TreeMap<Integer, SkeletonData> read(final Reader reader) throws IOException
	{
		warnings.clear();
		names.clear();
		units = "";
		final LineReader lr = new LineReader( reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader( reader ) );
		final String first = lr.next();
		format = detectFormat( first );
		switch(format)
		{
		case FORMAT_ROIS:
			return readROIs( lr, first );
		case FORMAT_INTERPOLATED:
			return readInterpolated( lr );
		default:
			throw new IOException( "Not a BigTrace ROIs or interpolated traces file." );
		}
	}
	
	/** properties of one ROI or group **/
	static final class Style
	{
		double pointSize = 0;
		int pointARGB = 0xFF00FF00;
		double lineThickness = 1;
		int lineARGB = 0xFF0000FF;
		
		Style copy()
		{
			final Style s = new Style();
			s.pointSize = pointSize;
			s.pointARGB = pointARGB;
			s.lineThickness = lineThickness;
			s.lineARGB = lineARGB;
			return s;
		}
	}
	
	private TreeMap<Integer, SkeletonData> readROIs(final LineReader lr, final String first) throws IOException
	{
		final TreeMap<Integer, SkeletonData> out = new TreeMap<>();
		final List<Style> groups = new ArrayList<>();
		final double [] voxel = new double [] {Double.NaN, Double.NaN, Double.NaN};
		int shapeInterpolation = 0;
		int smoothWindow = 1;
		
		//current ROI
		int roiNumber = 0;
		String type = "";
		String name = "";
		int timePoint = 0;
		Style style = new Style();
		Style groupStyle = null;
		boolean bInROIs = false;
		int nSkipped = 0;
		
		String line = first;
		while(line != null)
		{
			final String [] f = line.split( "," , -1);
			final String key = f[0].trim();
			if(!bInROIs)
			{
				switch(key)
				{
				case "BT_Group":
					groupStyle = new Style();
					groups.add( groupStyle );
					break;
				case "BigTrace_ROIs":
					bInROIs = true;
					break;
				default:
					if(groupStyle != null)
						readStyle( key, f, groupStyle, lr );
				}
				line = lr.next();
				continue;
			}
			switch(key)
			{
			case "ImageUnits":
				units = value( f, lr );
				break;
			case "ImageVoxelWidth":
				voxel[0] = parseDouble( value( f, lr ), lr );
				break;
			case "ImageVoxelHeight":
				voxel[1] = parseDouble( value( f, lr ), lr );
				break;
			case "ImageVoxelDepth":
				voxel[2] = parseDouble( value( f, lr ), lr );
				break;
			case "ROI Shape Interpolation":
				shapeInterpolation = (int) parseDouble( value( f, lr ), lr );
				break;
			case "Smooth window":
				smoothWindow = (int) parseDouble( value( f, lr ), lr );
				break;
			case "BT_Roi":
				roiNumber = (int) parseDouble( value( f, lr ), lr );
				type = "";
				name = "";
				timePoint = 0;
				style = new Style();
				break;
			case "Type":
				type = value( f, lr );
				break;
			case "Name":
				//names can contain commas
				name = line.substring( line.indexOf( ',' ) + 1 );
				break;
			case "TimePoint":
				timePoint = (int) parseDouble( value( f, lr ), lr );
				break;
			case "GroupInd":
				final int g = (int) parseDouble( value( f, lr ), lr );
				if(g >= 0 && g < groups.size())
					style = groups.get( g ).copy();
				break;
			case "Vertices":
				final int nVert = (int) parseDouble( value( f, lr ), lr );
				final double [][] vertices = readPoints( lr, nVert );
				double [][] nodes = null;
				switch(type)
				{
				case "Point":
				case "Polyline":
					nodes = vertices;
					break;
				case "LineTrace":
					nodes = readLineTrace( lr, vertices );
					if(bSmooth && shapeInterpolation > 0)
						nodes = smooth( nodes, smoothWindow );
					break;
				default:
					nSkipped++;
				}
				if(nodes != null)
				{
					if(Double.isNaN( voxel[0] ) || Double.isNaN( voxel[1] ) || Double.isNaN( voxel[2] ))
					{
						warn( "no voxel size in the file, coordinates are in voxels." );
						for(int d = 0; d < 3; d++)
							voxel[d] = 1.0;
					}
					final boolean bPoint = type.equals( "Point" );
					final double minVoxel = Math.min( voxel[0], Math.min( voxel[1], voxel[2] ) );
					final double radius = 0.5 * minVoxel * (bPoint ? style.pointSize : style.lineThickness);
					if(addROI( out, timePoint, roiNumber, nodes, voxel, radius, bPoint ? style.pointARGB : style.lineARGB ) && !name.isEmpty())
						names.put( roiNumber, name );
				}
				break;
			default:
				readStyle( key, f, style, lr );
			}
			line = lr.next();
		}
		if(!bInROIs)
			throw new IOException( "No ROIs section (BigTrace_ROIs) in the file." );
		if(nSkipped > 0)
			warn( nSkipped + " ROI(s) of type Plane or Box skipped." );
		return out;
	}
	
	/** PointSize, PointColor, LineThickness, LineColor of a ROI or a group **/
	private static void readStyle(final String key, final String [] f, final Style s, final LineReader lr) throws IOException
	{
		switch(key)
		{
		case "PointSize":
			s.pointSize = parseDouble( value( f, lr ), lr );
			break;
		case "LineThickness":
			s.lineThickness = parseDouble( value( f, lr ), lr );
			break;
		case "PointColor":
			s.pointARGB = parseColor( f, lr );
			break;
		case "LineColor":
			s.lineARGB = parseColor( f, lr );
			break;
		default:
			break;
		}
	}
	
	/** reads SegmentsNumber and the segments after the vertices of a LineTrace, returns all points **/
	private static double [][] readLineTrace(final LineReader lr, final double [][] vertices) throws IOException
	{
		final String line = lr.next();
		if(line == null || !line.startsWith( "SegmentsNumber" ))
			throw lr.error( "expected SegmentsNumber" );
		final int nSegments = (int) parseDouble( value( line.split( "," ), lr ), lr );
		final List<double []> points = new ArrayList<>();
		if(nSegments == 0 && vertices.length > 0)
			points.add( vertices[0] );
		for(int s = 0; s < nSegments; s++)
		{
			final String [] header = lr.nextRequired().split( "," );
			if(header.length < 4 || !header[0].trim().equals( "Segment" ))
				throw lr.error( "expected Segment" );
			final double [][] seg = readPoints( lr, (int) parseDouble( header[3], lr ) );
			//each segment starts at the end of the previous one
			for(int i = (s == 0 || points.isEmpty()) ? 0 : 1; i < seg.length; i++)
				points.add( seg[i] );
		}
		return points.toArray( new double [0][] );
	}
	
	private static double [][] readPoints(final LineReader lr, final int n) throws IOException
	{
		if(n < 0)
			throw lr.error( "negative number of points" );
		final double [][] out = new double [n][];
		for(int i = 0; i < n; i++)
		{
			final String [] f = lr.nextRequired().split( "," );
			if(f.length < 3)
				throw lr.error( "expected x,y,z" );
			out[i] = new double [] {parseDouble( f[0], lr ), parseDouble( f[1], lr ), parseDouble( f[2], lr )};
		}
		return out;
	}
	
	/**
	 * Running average along the curve, as BigTrace does for "smooth" ROI shapes:
	 * end points stay, the window shrinks near the ends.
	 */
	static double [][] smooth(final double [][] points, final int window)
	{
		final int n = points.length;
		final int halfMax = window / 2;
		if(n < 3 || halfMax < 1)
			return points;
		//prefix sums
		final double [][] cum = new double [n + 1][3];
		for(int i = 0; i < n; i++)
			for(int d = 0; d < 3; d++)
				cum[i + 1][d] = cum[i][d] + points[i][d];
		final double [][] out = new double [n][];
		for(int i = 0; i < n; i++)
		{
			final int half = Math.min( halfMax, Math.min( i, n - 1 - i ) );
			out[i] = new double [3];
			for(int d = 0; d < 3; d++)
				out[i][d] = ( cum[i + half + 1][d] - cum[i - half][d] ) / ( 2 * half + 1 );
		}
		return out;
	}
	
	private TreeMap<Integer, SkeletonData> readInterpolated(final LineReader lr) throws IOException
	{
		//ROI number -> points (in order of the file)
		final Map<Integer, InterpolatedROI> rois = new LinkedHashMap<>();
		final List<String> groupNames = new ArrayList<>();
		String line;
		while((line = lr.next()) != null)
		{
			if(line.trim().isEmpty())
				continue;
			final String [] f = line.split( ",", -1 );
			if(f.length < 9)
			{
				warn( "line " + lr.lineNumber + ": expected 9 columns, skipped." );
				continue;
			}
			final int roiNumber = (int) parseDouble( f[0], lr );
			InterpolatedROI roi = rois.get( roiNumber );
			if(roi == null)
			{
				roi = new InterpolatedROI();
				//name can contain commas: type, group and time point are the last three columns
				roi.group = f[f.length - 2];
				roi.name = String.join( ",", java.util.Arrays.copyOfRange( f, 5, f.length - 3 ) );
				roi.timePoint = (int) parseDouble( f[f.length - 1], lr );
				if(!groupNames.contains( roi.group ))
					groupNames.add( roi.group );
				rois.put( roiNumber, roi );
			}
			roi.points.add( new double [] {parseDouble( f[1], lr ), parseDouble( f[2], lr ), parseDouble( f[3], lr )} );
			roi.radii.add( parseDouble( f[4], lr ) );
		}
		final TreeMap<Integer, SkeletonData> out = new TreeMap<>();
		final double [] unit = new double [] {1.0, 1.0, 1.0};
		for(final Map.Entry<Integer, InterpolatedROI> e : rois.entrySet())
		{
			final InterpolatedROI roi = e.getValue();
			final Integer argb = groupNames.size() > 1 ? groupColor( groupNames.indexOf( roi.group ) ) : null;
			final double [][] nodes = roi.points.toArray( new double [0][] );
			final double [] radii = new double [nodes.length];
			for(int i = 0; i < radii.length; i++)
				radii[i] = roi.radii.get( i );
			if(addROI( out, roi.timePoint, e.getKey(), nodes, unit, radii, argb ) && !roi.name.isEmpty())
				names.put( e.getKey(), roi.name );
		}
		return out;
	}
	
	static final class InterpolatedROI
	{
		String group = "";
		String name = "";
		int timePoint = 0;
		final List<double []> points = new ArrayList<>();
		final List<Double> radii = new ArrayList<>();
	}
	
	/** colors for ROI groups of interpolated CSV files **/
	static int groupColor(final int groupIndex)
	{
		//blue, red, magenta, then the cycle of SkeletonData custom type colors
		return SkeletonData.typeColor( 2 + groupIndex );
	}
	
	private boolean addROI(final TreeMap<Integer, SkeletonData> out, final int timePoint, final int roiNumber, final double [][] nodes, 
			final double [] scale, final double radius, final Integer argb)
	{
		final double [] radii = new double [nodes.length];
		java.util.Arrays.fill( radii, Math.max( 0.0, radius ) );
		return addROI( out, timePoint, roiNumber, nodes, scale, radii, argb );
	}
	
	/** returns false if the ROI was skipped **/
	private boolean addROI(final TreeMap<Integer, SkeletonData> out, final int timePoint, final int roiNumber, final double [][] nodes, 
			final double [] scale, final double [] radii, final Integer argb)
	{
		if(nodes.length == 0)
		{
			warn( "ROI " + roiNumber + " has no points, skipped." );
			return false;
		}
		final SkeletonData data = out.computeIfAbsent( Math.max( 0, timePoint ), t -> new SkeletonData() );
		if(data.getBranch( roiNumber ) != null)
		{
			warn( "more than one ROI with number " + roiNumber + ", the later one is skipped." );
			return false;
		}
		final double [] xyz = new double [nodes.length * 3];
		for(int i = 0; i < nodes.length; i++)
			for(int d = 0; d < 3; d++)
				xyz[i * 3 + d] = nodes[i][d] * scale[d];
		for(int i = 0; i < radii.length; i++)
		{
			if(!Double.isFinite( radii[i] ) || radii[i] < 0)
				radii[i] = 0;
		}
		data.addBranch( roiNumber, xyz, radii, argb == null ? null : new int [] {argb}, 
				SkeletonData.NO_PARENT, 0, SkeletonData.TYPE_UNDEFINED );
		return true;
	}
	
	/** BigTrace colors are R,G,B,A (0-255) **/
	private static int parseColor(final String [] f, final LineReader lr) throws IOException
	{
		if(f.length < 5)
			throw lr.error( "expected R,G,B,A color" );
		final int [] c = new int [4];
		for(int i = 0; i < 4; i++)
			c[i] = Math.max( 0, Math.min( 255, (int) parseDouble( f[i + 1], lr ) ) );
		return ( c[3] << 24 ) | ( c[0] << 16 ) | ( c[1] << 8 ) | c[2];
	}
	
	private static String value(final String [] f, final LineReader lr) throws IOException
	{
		if(f.length < 2)
			throw lr.error( "missing value" );
		return f[1].trim();
	}
	
	private static double parseDouble(final String s, final LineReader lr) throws IOException
	{
		try
		{
			final double v = Double.parseDouble( s.trim() );
			if(!Double.isFinite( v ))
				throw lr.error( "not a finite number '" + s + "'" );
			return v;
		}
		catch ( NumberFormatException e )
		{
			throw lr.error( "not a number '" + s + "'" );
		}
	}
	
	private void warn(final String s)
	{
		if(warnings.size() < 1000)
			warnings.add( s );
	}
	
	/** reads lines and counts them, for error messages **/
	static final class LineReader
	{
		final BufferedReader br;
		int lineNumber = 0;
		
		LineReader(final BufferedReader br)
		{
			this.br = br;
		}
		
		String next() throws IOException
		{
			final String line = br.readLine();
			if(line != null)
				lineNumber++;
			return line;
		}
		
		String nextRequired() throws IOException
		{
			final String line = next();
			if(line == null)
				throw error( "file ends too early" );
			return line;
		}
		
		IOException error(final String s)
		{
			return new IOException( "line " + lineNumber + ": " + s );
		}
	}
}
