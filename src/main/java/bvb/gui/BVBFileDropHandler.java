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
package bvb.gui;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.File;
import java.net.URI;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;

import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.data.PanelAddSources;
import bvb.io.shapes.BigTraceImport;
import bvb.gui.shapes.PanelAddShapes;
import bvb.io.shapes.PLYHeader;
import ij.IJ;
import ij.Prefs;

/** Loads files and folders dragged from the OS file manager onto BVB window,
 * using the same loaders as "Add volumes" / "Add shapes" panels. **/
public class BVBFileDropHandler extends TransferHandler
{
	private static final long serialVersionUID = 1L;

	/** Linux file managers often offer only this flavor **/
	static final DataFlavor uriListFlavor = createUriListFlavor();
	
	final BigVolumeBrowser bvb;
	
	public BVBFileDropHandler(final BigVolumeBrowser bvb_)
	{
		bvb = bvb_;
	}
	
	static DataFlavor createUriListFlavor()
	{
		try
		{
			return new DataFlavor("text/uri-list;class=java.lang.String");
		}
		catch ( ClassNotFoundException e )
		{
			return null;
		}
	}
	
	static boolean hasFileFlavor(final TransferSupport support)
	{
		return support.isDataFlavorSupported( DataFlavor.javaFileListFlavor ) 
				|| (uriListFlavor != null && support.isDataFlavorSupported( uriListFlavor ));
	}
	
	@Override
	public boolean canImport(final TransferSupport support)
	{
		if(!support.isDrop() || bvb.getInputLock() || !hasFileFlavor(support))
			return false;
		//never let the source treat it as a move
		if((support.getSourceDropActions() & COPY) == COPY)
		{
			support.setDropAction( COPY );
		}
		return true;
	}
	
	@Override
	public boolean importData(final TransferSupport support)
	{
		if(!canImport(support))
			return false;
		
		final List<File> files = new ArrayList<>();
		final List<String> remote = new ArrayList<>();
		try
		{
			readTransferable(support.getTransferable(), files, remote);
		}
		catch ( Exception e )
		{
			IJ.log( "BVB: cannot read dropped files (" + e.toString() + ")." );
			return false;
		}
		if(files.isEmpty() && remote.isEmpty())
			return false;
		
		//do not block the drag source, loaders show dialogs (EDT) and use their own threads
		SwingUtilities.invokeLater( () -> loadAll(files, remote) );
		return true;
	}
	
	/** fills local files and remote locations (http(s)/s3 URIs) from the dropped data **/
	static void readTransferable(final Transferable t, final List<File> files, final List<String> remote) throws Exception
	{
		if(t.isDataFlavorSupported( DataFlavor.javaFileListFlavor ))
		{
			final List<?> list = (List<?>) t.getTransferData( DataFlavor.javaFileListFlavor );
			for(Object o : list)
			{
				if(o instanceof File)
					files.add( (File) o );
			}
		}
		if(files.isEmpty() && uriListFlavor != null && t.isDataFlavorSupported( uriListFlavor ))
		{
			parseUriList((String) t.getTransferData( uriListFlavor ), files, remote);
		}
	}
	
	/** parses text/uri-list (RFC 2483): one URI per line, # lines are comments **/
	static void parseUriList(final String data, final List<File> files, final List<String> remote)
	{
		if(data == null)
			return;
		for(String line : data.split( "\r?\n" ))
		{
			line = line.trim();
			if(line.isEmpty() || line.startsWith( "#" ))
				continue;
			try
			{
				final URI uri = new URI(line);
				final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
				switch(scheme)
				{
				case "file":
					files.add( uriToFile(uri) );
					break;
				case "http":
				case "https":
				case "s3":
					remote.add( line );
					break;
				default:
					IJ.log( "BVB: dropped item " + line + " is not supported, skipped." );
				}
			}
			catch ( Exception e )
			{
				IJ.log( "BVB: cannot parse dropped item " + line + ", skipped." );
			}
		}
	}
	
	static File uriToFile(final URI uri)
	{
		try
		{
			return Paths.get( uri ).toFile();
		}
		catch ( IllegalArgumentException e )
		{
			//e.g. file://localhost/path (authority present)
			return new File(uri.getPath());
		}
	}
	
	void loadAll(final List<File> files, final List<String> remote)
	{
		if(bvb.bvbCards == null)
			return;
		if(!files.isEmpty())
		{
			final String sParent = files.get( 0 ).getAbsoluteFile().getParent();
			if(sParent != null)
			{
				BVBSettings.lastDir = sParent;
				Prefs.set( "BVB.lastDir",  BVBSettings.lastDir );
			}
		}
		for(final File f : files)
		{
			try
			{
				loadFile(f);
			}
			catch ( Exception e )
			{
				IJ.log( "BVB: could not load dropped " + f.getName() + " (" + e.toString() + ")." );
				e.printStackTrace();
			}
		}
		for(final String location : remote)
		{
			try
			{
				bvb.bvbCards.panelAddSources.openZarr( location );
			}
			catch ( Exception e )
			{
				IJ.log( "BVB: could not open dropped " + location + " (" + e.toString() + ")." );
				e.printStackTrace();
			}
		}
	}
	
	/** what kind of loader is used for the dropped file/folder **/
	enum DropKind { ZARR, BDV_XML, H5, SPOTS_TABLE, LAS, PLY, MESH, SKELETON, BIOFORMATS, UNSUPPORTED }
	
	static DropKind classify(final File f)
	{
		if(f.isDirectory())
		{
			return isZarrOrN5Folder(f) ? DropKind.ZARR : DropKind.UNSUPPORTED;
		}
		switch(getExtension(f))
		{
		case "xml":
			return DropKind.BDV_XML;
		case "h5":
			return DropKind.H5;
		case "csv":
			//BigTrace ROIs or interpolated traces
			if(BigTraceImport.detectFormat( f ) != BigTraceImport.FORMAT_UNKNOWN)
				return DropKind.SKELETON;
			return DropKind.SPOTS_TABLE;
		case "tsv":
		case "txt":
			return DropKind.SPOTS_TABLE;
		case "las":
		case "laz":
			return DropKind.LAS;
		case "ply":
			return DropKind.PLY;
		case "stl":
		case "wrl":
		case "gltf":
		case "glb":
			return DropKind.MESH;
		case "swc":
		case "traces":
			return DropKind.SKELETON;
		default:
			return DropKind.BIOFORMATS;
		}
	}
	
	void loadFile(final File f)
	{
		if(!f.exists())
		{
			IJ.log( "BVB: dropped " + f.getPath() + " does not exist, skipped." );
			return;
		}
		final PanelAddSources panelSources = bvb.bvbCards.panelAddSources;
		final PanelAddShapes panelShapes = bvb.bvbCards.panelAddShapes;
		
		switch(classify(f))
		{
		case ZARR:
			panelSources.openZarr( f.getAbsolutePath() );
			break;
		case BDV_XML:
			panelSources.loadBDVXML( f );
			break;
		case H5:
			final String sPath = f.getPath();
			final File fXML = new File(sPath.substring( 0, sPath.length() - 2 ) + "xml");
			if(fXML.exists())
			{
				IJ.log( "Opening " + fXML.getName() + " instead of " + f.getName() + ".");
				panelSources.loadBDVXML( fXML );
			}
			else
			{
				panelSources.loadBioFormats( f );
			}
			break;
		case SPOTS_TABLE:
			panelShapes.loadSpotsDialog( f );
			break;
		case LAS:
			panelShapes.importLAS( f );
			break;
		case PLY:
			if(PLYHeader.hasFaces( f ))
				panelShapes.loadMeshFile( f );
			else
				panelShapes.importPLY( f );
			break;
		case MESH:
			panelShapes.loadMeshFile( f );
			break;
		case SKELETON:
			panelShapes.loadSkeletonFile( f );
			break;
		case BIOFORMATS:
			panelSources.loadBioFormats( f );
			break;
		case UNSUPPORTED:
		default:
			IJ.log( "BVB: dropped folder " + f.getName() + " is not recognized as OME-Zarr/N5, skipped." );
		}
	}
	
	static boolean isZarrOrN5Folder(final File dir)
	{
		final String sName = dir.getName().toLowerCase(Locale.ROOT);
		if(sName.endsWith( ".zarr" ) || sName.endsWith( ".n5" ))
			return true;
		final String [] markers = {".zattrs", ".zgroup", ".zarray", "zarr.json", "attributes.json"};
		for(String marker : markers)
		{
			if(new File(dir, marker).exists())
				return true;
		}
		return false;
	}
	
	static String getExtension(final File f)
	{
		final String sName = f.getName();
		final int i = sName.lastIndexOf( '.' );
		return i > 0 ? sName.substring( i + 1 ).toLowerCase(Locale.ROOT) : "";
	}
}
