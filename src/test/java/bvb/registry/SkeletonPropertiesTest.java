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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import com.fasterxml.jackson.core.type.TypeReference;

import bvb.animation.utils.PropertyBinding;
import bvb.core.BigVolumeBrowser;
import bvb.io.codecs.ValueCodec;
import bvb.io.dto.PropertyStateDTO;
import bvb.io.dto.SerializationIO;
import bvb.scene.VisMesh;
import bvb.shapes.BasicShape;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;

/** skeleton settings go through scene/animation storage (codecs + JSON) **/
public class SkeletonPropertiesTest
{
	static SkeletonData data()
	{
		return new SkeletonData()
				.addBranch( 0, new double[] {0, 0, 0}, new double[] {3}, 0xFFFFFFFF, -1, 0, SkeletonData.TYPE_SOMA )
				.addBranch( 1, new double[] {0, 0, 0, 10, 0, 0}, new double[] {1, 0.5}, 0xFF00FF00, 0, 0, SkeletonData.TYPE_AXON );
	}
	
	@SuppressWarnings( { "rawtypes", "unchecked" } )
	static void copyThroughJSON( final PropertyRegistry reg, final String fromId, final String toId ) throws Exception
	{
		//save, as SceneStateDTO.captureState does
		final List<PropertyStateDTO> saved = new ArrayList<>();
		for(final String name : PropertyRegistry.getPropertyNames( reg.objectHashStorage.getObjectFromHash( fromId ) ))
		{
			//transform and clip properties need the BVB panels, not available here
			if(name.startsWith( "transform_" ) || name.startsWith( "clip_" ))
				continue;
			final PropertyBinding<Object> b = reg.get( fromId, name );
			assertNotNull( "no binding for " + name, b );
			final Object value = b.property.get();
			final ValueCodec codec = BigVolumeBrowser.registry.getByClass( value.getClass() );
			assertNotNull( "no codec for " + name, codec );
			final PropertyStateDTO dto = new PropertyStateDTO();
			dto.propertyName = name;
			dto.valueType = codec.getTypeId();
			dto.value = codec.encode( value );
			saved.add( dto );
		}
		final String json = SerializationIO.MAPPER.writeValueAsString( saved );
		final List<PropertyStateDTO> loaded = SerializationIO.MAPPER.readValue( json, new TypeReference<List<PropertyStateDTO>>() {} );
		//restore, as SceneStateDTO.restoreState does
		for(final PropertyStateDTO dto : loaded)
		{
			final PropertyBinding<Object> b = reg.get( toId, dto.propertyName );
			final ValueCodec codec = BigVolumeBrowser.registry.getById( dto.valueType );
			b.property.set( codec.decode( dto.value ) );
		}
	}
	
	static PropertyRegistry registry( final ObjectHashStorage storage )
	{
		final PropertyRegistry reg = new PropertyRegistry();
		reg.objectHashStorage = storage;
		return reg;
	}
	
	@Test
	public void testPropertyNames()
	{
		final List<String> names = PropertyRegistry.getPropertyNames( new SkeletonShape( data(), "s" ) );
		assertTrue( names.contains( "skel_radiusScale" ) );
		assertTrue( names.contains( "skel_useRadii" ) );
		assertTrue( names.contains( "skel_defaultRadius" ) );
		assertTrue( names.contains( "skel_tubeSides" ) );
		assertTrue( names.contains( "skel_useNodeColors" ) );
		assertTrue( names.contains( "skel_renderMode" ) );
		assertTrue( names.contains( "skel_lineWidth" ) );
		assertTrue( names.contains( "skel_showNodes" ) );
		assertTrue( names.contains( "skel_nodeScale" ) );
		//mesh properties still there
		assertTrue( names.contains( "mesh_color" ) );
		assertTrue( names.contains( "mesh_surfaceRenderType" ) );
	}
	
	@Test
	public void testRoundTrip() throws Exception
	{
		final SkeletonShape a = new SkeletonShape( data(), "a" );
		final SkeletonShape b = new SkeletonShape( data(), "b" );
		final ObjectHashStorage storage = new ObjectHashStorage();
		storage.addShapes( Collections.singletonList( (BasicShape) a ), "a" );
		storage.addShapes( Collections.singletonList( (BasicShape) b ), "b" );
		final PropertyRegistry reg = registry( storage );
		
		a.setRadiusScale( 2.5 );
		a.setUseRadii( false );
		a.setDefaultRadius( 0.7 );
		a.setTubeSides( 12 );
		a.setUseNodeColors( false );
		a.setColor( new Color( 10, 20, 30, 200 ) );
		a.setSurfaceRender( VisMesh.SURFACE_SHINY );
		a.setSkeletonRenderMode( SkeletonShape.RENDER_LINES );
		a.setLineWidth( 3.5f );
		a.setShowNodes( true );
		a.setNodeScale( 2.25 );
		
		copyThroughJSON( reg, storage.getBVBHashString( a ), storage.getBVBHashString( b ) );
		
		assertEquals( 2.5, b.getRadiusScale(), 0.0 );
		assertFalse( b.isRadiiUsed() );
		assertEquals( 0.7, b.getDefaultRadius(), 0.0 );
		assertEquals( 12, b.getTubeSides() );
		assertFalse( b.isNodeColorsWanted() );
		assertEquals( new Color( 10, 20, 30, 200 ), b.getColor() );
		assertEquals( VisMesh.SURFACE_SHINY, b.getSurfaceRender() );
		assertEquals( SkeletonShape.RENDER_LINES, b.getSkeletonRenderMode() );
		assertEquals( 3.5f, b.getLineWidth(), 0f );
		assertTrue( b.isNodesShown() );
		assertEquals( 2.25, b.getNodeScale(), 0.0 );
		assertTrue( b.isTransparent() );
	}
	
	@Test
	public void testAutomaticDefaultRadius() throws Exception
	{
		final SkeletonShape a = new SkeletonShape( data(), "a" );
		final SkeletonShape b = new SkeletonShape( data(), "b" );
		b.setDefaultRadius( 3.0 );
		final ObjectHashStorage storage = new ObjectHashStorage();
		storage.addShapes( Collections.singletonList( (BasicShape) a ), "a" );
		storage.addShapes( Collections.singletonList( (BasicShape) b ), "b" );
		
		//automatic (NaN) is stored as 0 and comes back as automatic
		copyThroughJSON( registry( storage ), storage.getBVBHashString( a ), storage.getBVBHashString( b ) );
		assertTrue( Double.isNaN( b.getDefaultRadius() ) );
	}
	
	@Test
	public void testIdReusedAfterRemove()
	{
		final ObjectHashStorage storage = new ObjectHashStorage();
		final SkeletonShape first = new SkeletonShape( data(), "neuron" );
		final SkeletonShape twin = new SkeletonShape( data(), "neuron" );
		storage.addShapes( Collections.singletonList( (BasicShape) first ), "neuron" );
		storage.addShapes( Collections.singletonList( (BasicShape) twin ), "neuron" );
		final String idFirst = storage.getBVBHashString( first );
		assertTrue( idFirst.startsWith( "0_" ) );
		assertTrue( storage.getBVBHashString( twin ).startsWith( "1_" ) );
		
		//remove and add again under the same name: same id as before
		storage.removeObjects( Collections.singletonList( first ) );
		final SkeletonShape again = new SkeletonShape( data(), "neuron" );
		storage.addShapes( Collections.singletonList( (BasicShape) again ), "neuron" );
		assertEquals( idFirst, storage.getBVBHashString( again ) );
	}
}
