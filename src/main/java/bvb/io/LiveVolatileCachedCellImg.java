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
package bvb.io;

import net.imglib2.cache.volatiles.CacheHints;
import net.imglib2.img.basictypeaccess.DataAccess;
import net.imglib2.img.cell.Cell;
import net.imglib2.img.cell.CellGrid;
import net.imglib2.type.NativeType;

import bdv.img.cache.VolatileCachedCellImg;
import bvvpg.core.blocks.LevelFallbackOrder;
import bvvpg.core.blocks.PartialTileUpload;

/**
 * Volatile cell image of data that is still being written.
 * <ul>
 * <li>{@link PartialTileUpload}: BVV uploads a GPU tile as soon as some of its cells are loaded
 * (missing cells as zeros) and again whenever more of its cells arrive, instead of waiting for all of them;</li>
 * <li>{@link LevelFallbackOrder}: where the needed level and all coarser ones are not written yet,
 * BVV shows finer levels instead (see {@link #levelsToTry}). {@link LiveN5ImgLoader} gives BigDataViewer
 * the same order through MipmapOrdering.</li>
 * </ul>
 */
public class LiveVolatileCachedCellImg< T extends NativeType< T >, A extends DataAccess >
		extends VolatileCachedCellImg< T, A > implements PartialTileUpload, LevelFallbackOrder
{
	/** the level order of live data, for BVV and BigDataViewer: best level, coarser ones, then finer ones */
	public static int[] liveLevelOrder( final int bestLevel, final int numLevels )
	{
		return LevelFallbackOrder.coarserThenFiner( bestLevel, numLevels );
	}

	@Override
	public int[] levelsToTry( final int bestLevel, final int numLevels )
	{
		return liveLevelOrder( bestLevel, numLevels );
	}

	@SuppressWarnings( "deprecation" )
	public LiveVolatileCachedCellImg( final CellGrid grid, final T type, final CacheHints cacheHints, final Get< Cell< A > > get )
	{
		super( grid, type, cacheHints, get );
	}
}
