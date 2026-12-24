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
package bvb.core;

import net.imglib2.realtransform.AffineTransform3D;

/**
 * Hook for a program that embeds BVB (a "host", for example SNT).
 * BVB never depends on the host: the host implements this interface and registers it 
 * with {@link BigVolumeBrowser#startBVB(String, BVBHost)} or {@link BigVolumeBrowser#addBVBHost(BVBHost)}.
 * <p>
 * A BVB restart (after some rendering settings change) builds a new window, viewer and cards,
 * so everything a host adds to the UI is lost. That is why {@link #install(BigVolumeBrowser)} 
 * is called again after every restart: put all UI changes there.
 * <p>
 * All methods have defaults, implement only what is needed.
 */
public interface BVBHost extends BigVolumeBrowser.Listener
{
	/**
	 * Adds the host's UI to BVB: cards ({@link BigVolumeBrowser#addCard}), 
	 * removing cards that do not apply ({@link BigVolumeBrowser#removeCard}, names in {@link BVBCards}),
	 * key bindings ({@link BigVolumeBrowser#getKeybindings()}) and mouse behaviours 
	 * ({@link BigVolumeBrowser#getTriggerbindings()}).
	 * Called on the Swing event thread when BVB starts (or when the host is added to a running BVB) 
	 * and again after every restart, once BVB's own UI is in place.
	 * @param bvb 
	 */
	default void install(final BigVolumeBrowser bvb) {}
	
	/** The current timepoint changed. Called on the thread that changed it (the Swing thread for the slider). 
	 * @param timePoint **/
	default void timePointChanged(final int timePoint) {}
	
	/** 
	 * The view (viewer transform) changed. Called often (every frame while the user drags), 
	 * on the thread that changed it; keep it short. The transform is a copy.
	 * @param viewerTransform 
	 */
	default void viewChanged(final AffineTransform3D viewerTransform) {}
	
	/**
	 * Whether BVB may restart now. A restart rebuilds the window and viewer, 
	 * and transient skeletons do not survive it, so a host can block it, for example while tracing.
	 * @return null if a restart is fine, otherwise a short reason shown to the user
	 *  (for example "Tracing in progress").
	 */
	default String getRestartBlockReason() { return null; }
	
	@Override
	default void bvbRestarted() {}
}
