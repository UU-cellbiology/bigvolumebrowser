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
package bvb.registry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import net.imglib2.RandomAccessibleInterval;

import bdv.tools.brightness.ConverterSetup;
import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import bvb.gui.data.BVBSpimDataInfo;
import bvb.io.dto.BVBObjectsDTO;
import bvb.shapes.BasicShape;
import bvb.utils.Misc;
import bvvpg.vistools.BvvStackSource;

public class ObjectHashStorage
{

	public final ConcurrentHashMap < Object, String > objectHash;
	public final ConcurrentHashMap < String, Object > hashObject;
	public final ConcurrentHashMap < String, Integer > stringIndex;
	
	public ObjectHashStorage()
	{	
		objectHash = new ConcurrentHashMap<>();	
		hashObject = new ConcurrentHashMap<>();	
		stringIndex = new ConcurrentHashMap<>();	
	}
	
	public void clear()
	{
		objectHash.clear();
		hashObject.clear();
		stringIndex.clear();
	}
	
	public void addBVVSources(final List<BvvStackSource<?>> bvvList, BVBSpimDataInfo info)
	{		
		if(bvvList == null)
			return;
		
		if(bvvList.size() == 0)
			return;
		
		final ArrayList< SourceAndConverter< ? > > sacList = Misc.bvvSourcesToSaCList(bvvList);
		
		for(final SourceAndConverter< ? > sac : sacList)
		{
			String hash = info.sourceDescription + sac.getSpimSource().getName();
			final Source< ? > src = sac.getSpimSource();
			final RandomAccessibleInterval< ? > rai0 = src.getSource( 0, 0 );
			if(rai0 != null)
			{
				final long[] dim = rai0.dimensionsAsLongArray();
				hash = hash + "[";
				for (int d = 0; d < 3; d++)
				{
					hash = hash + Long.toString( dim[d] );
					if( d < 2 )
					{
						hash = hash + "x";
					}					
				}
				hash = hash + "]";
			}							
			final int ind = getHashIndex(hash);
			
			hash = Integer.toString( ind ) + "_" + hash;
			objectHash.put(bvvList.get(0).getBvvHandle().getConverterSetups().getConverterSetup( sac ), hash);
			hashObject.put( hash, bvvList.get(0).getBvvHandle().getConverterSetups().getConverterSetup( sac ) );
			//System.out.println(hash);

		}
		
	}
	
	public void addShapes(final List<BasicShape> shapes_in, String shapeGroupName)
	{
		for(final BasicShape sh : shapes_in)
		{
			String hash = "";
			hash = hash  + sh.getClass().getName();
			hash = hash + sh.toString() + shapeGroupName;
			final int ind = getHashIndex(hash);			
			hash = Integer.toString( ind ) + "_" + hash;
			objectHash.put(sh, hash);
			hashObject.put( hash, sh );
			//System.out.println(hash);
		}
	}
	
	/** forgets objects (for example, removed shapes) **/
	public void removeObjects(final Collection<?> objects)
	{
		for(final Object obj : objects)
		{
			final String hash = objectHash.remove( obj );
			if(hash != null)
			{
				hashObject.remove( hash );
			}
		}
	}
	
	/** In case the same files are loaded, let's just number them.
	 *  Takes the smallest number not in use, so an object removed and 
	 *  added again gets its old id back (and saved scenes/animations still find it). **/
	int getHashIndex(String hash)
	{
		int ind = 0;
		while(hashObject.containsKey( Integer.toString( ind ) + "_" + hash ))
		{
			ind++;
		}
		stringIndex.put( hash, ind );
		return ind;
	}
	
	public String getBVBHashString(final Object obj)
	{
		if(obj instanceof ConverterSetup || obj instanceof BasicShape)
		{
			String out = objectHash.get( obj );
			if(out == null)
			{
				System.err.println("Warning! Cannot find the BVB hash name for " + obj.toString());
			}
			return out;
		}
		System.err.println("Error! Requesting hash of unknown BVB object.");
		return null;

	}
	
	public Object getObjectFromHash(final String hash)
	{
		return hashObject.get( hash );
	}

	public List<String> getAllObjectIDs()
	{
		return new ArrayList<>( hashObject.keySet());
	}
	
	public BVBObjectsDTO toDTO()
	{
		BVBObjectsDTO out = new BVBObjectsDTO();
		out.presentObjectsNames = getAllObjectIDs();
		return out;
	}
	
}
