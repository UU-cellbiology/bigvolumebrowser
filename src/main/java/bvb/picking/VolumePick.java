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
package bvb.picking;

import bvvpg.vistools.BvvStackSource;

/**
 * Result of picking a volume: the point a click on the viewer lands on inside one source.
 * See {@link VolumePicker}.
 */
public class VolumePick
{
	/** the source that was hit (null when picking a bare image with {@link VolumePicker#pick}) **/
	public BvvStackSource< ? > source;

	/** timepoint the pixels were read from **/
	public int timePoint;

	/** position in world (calibrated) coordinates, the space of skeletons and shapes **/
	public final double [] world = new double[3];

	/** position in voxel coordinates of the full resolution level (level 0) **/
	public final long [] voxel = new long[3];

	/** pixel value there (level 0) **/
	public double value;

	/** distance from the near clipping plane along the click ray, world units; the smaller, the closer to the viewer **/
	public double depth;

	/** render type of the source when picked: 0 = maximum intensity, 1 = volumetric, 2 = surface **/
	public int renderType;

	@Override
	public String toString()
	{
		return String.format( "VolumePick[%s, t %d, world (%.3f, %.3f, %.3f), voxel (%d, %d, %d), value %s, depth %.3f]",
				source == null ? "image" : source.getSources().get( 0 ).getSpimSource().getName(), timePoint,
				world[0], world[1], world[2], voxel[0], voxel[1], voxel[2], value, depth );
	}
}
