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
package bvb.gui.data;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

import net.imglib2.RandomAccessibleInterval;
import net.imglib2.type.numeric.integer.UnsignedByteType;
import net.imglib2.type.numeric.integer.UnsignedShortType;
import net.imglib2.util.ValuePair;
import ome.zarr.imglib2.util.ZarrUtils;

import bvb.core.BVBSettings;
import bvb.core.BVVSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.ColorTextOverlayAnimator.TextPosition;
import bvb.io.ImagePlusToSpimDataBvv;
import bvb.io.N5OpenDialog;
import bvb.io.OmeZarrBVB;
import bvb.io.OmeZarrSelectionDialog;
import bvb.scijava.OpenInBVBCommand;

import ij.IJ;
import ij.ImagePlus;
import ij.Prefs;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.sequence.BasicImgLoader;

public class PanelAddSources extends JPanel
{
	
	final JButton butBioFormats;

	final JButton butFIJI;
	
	final JButton butBDVXML;
	
	final JButton butZarr;
	
	final BigVolumeBrowser bvb;
	
	public PanelAddSources(final BigVolumeBrowser bvb_)
	{
		super(new GridBagLayout());	
		
		bvb = bvb_;
		//this.setBorder(new PanelTitle(" Add data "));
	    GridBagConstraints gbc = new GridBagConstraints();
	    
		URL icon_path = this.getClass().getResource(BVBSettings.sIconPath + BVBSettings.sUITheme + "bvb.png");
	    ImageIcon tabIcon = new ImageIcon(icon_path);
	    butBioFormats = new JButton(tabIcon);
	    butBioFormats.setToolTipText("Load TIF/BioFormats");
	    butBioFormats.addActionListener( (e) -> loadBioFormatsDialog());				

		icon_path = this.getClass().getResource(BVBSettings.sIconPath + "fiji-logo.png");
	    tabIcon = new ImageIcon(icon_path);
	    butFIJI = new JButton(tabIcon);
	    butFIJI.setToolTipText("Load Current Image");
	    
	    butFIJI.addActionListener((e) -> loadImagePlus());	
	    
		icon_path = this.getClass().getResource(BVBSettings.sIconPath + "bdv-logo.png");
	    tabIcon = new ImageIcon(icon_path);
	    butBDVXML = new JButton(tabIcon);
	    butBDVXML.setToolTipText("Load BDV XML/HDF5");
	    butBDVXML.addActionListener( (e) ->	loadBDVXMLDialog());	
	    
		icon_path = this.getClass().getResource(BVBSettings.sIconPath + BVBSettings.sUITheme + "zarr-logo.png");
	    tabIcon = new ImageIcon(icon_path);
	    butZarr = new JButton(tabIcon);
	    butZarr.setToolTipText("Load N5/Zarr/OME-NGFF (right-click: live OME-Zarr)");
	    butZarr.addActionListener( (e) -> loadZarrDialog());
	    final JPopupMenu zarrMenu = new JPopupMenu();
	    final JMenuItem itemLive = new JMenuItem("Load live OME-Zarr (still being written)...");
	    itemLive.addActionListener( (e) -> new N5OpenDialog().openBVB( bvb, true ) );
	    zarrMenu.add( itemLive );
	    final JMenuItem itemStopLive = new JMenuItem("Stop live updates (show missing blocks as empty)");
	    itemStopLive.addActionListener( (e) -> bvb.stopLiveUpdates() );
	    zarrMenu.add( itemStopLive );
	    butZarr.setComponentPopupMenu( zarrMenu );	
	    
	    gbc.insets = new Insets(4, 3, 4, 3);

	    gbc.gridx = 0;
	    gbc.gridy = 0;

	    this.add(butBioFormats, gbc);

	    gbc.gridx++;
	    this.add(butBDVXML, gbc);
	    
	    gbc.gridx++;
	    this.add(butFIJI, gbc);
	    
	    gbc.gridx++;
	    this.add(butZarr, gbc);

	    
	}
	
	public void loadBDVXMLDialog()
	{		
        JFileChooser chooser = new JFileChooser(BVBSettings.lastDir);
        chooser.setDialogTitle( "Open BigDataViewer XML/HDF5" );
        FileNameExtensionFilter filter = new FileNameExtensionFilter(
                "BigDataViewer XML/HDF5", "xml");
        chooser.setFileFilter(filter);
        
        int returnVal = chooser.showOpenDialog(null);
        
        if(returnVal == JFileChooser.APPROVE_OPTION) 
        {
            BVBSettings.lastDir = chooser.getSelectedFile().getParent();
            Prefs.set( "BVB.lastDir",  BVBSettings.lastDir );
            loadBDVXML( chooser.getSelectedFile() );
        }
	}
	
	/** loads BigDataViewer XML/HDF5 dataset, f is the XML file **/
	public void loadBDVXML(final File f)
	{
		final String sFilename = f.getPath();
		bvb.showOverlayText( "Loading " + f.getName() + ",\nplease wait...", 3000, TextPosition.CENTER );
		ExecutorService executor = Executors.newSingleThreadExecutor();
		executor.submit(() -> {
			final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = 
					bvb.spimDataWrapper.createSpimDataBDVorBF( sFilename, 0 );
		    SwingUtilities.invokeLater(() -> {
		    	bvb.addSpimData( spimDataInfo.getA(), spimDataInfo.getB() );
		    });
		});
		//let the thread end after loading
		executor.shutdown();
	}
	
	public void loadBioFormatsDialog()
	{		
        JFileChooser chooser = new JFileChooser(BVBSettings.lastDir);
        chooser.setDialogTitle( "Open TIF or BioFormats readable files" );
        
        int returnVal = chooser.showOpenDialog(null);
        
        if(returnVal == JFileChooser.APPROVE_OPTION) 
        {
            BVBSettings.lastDir = chooser.getSelectedFile().getParent();
            Prefs.set( "BVB.lastDir",  BVBSettings.lastDir );
            loadBioFormats( chooser.getSelectedFile() );
        }
	}
	
	/** loads TIF or BioFormats readable file. 
	 * For XML/HDF5 files asks whether to open them as BDV dataset. **/
	public void loadBioFormats(final File f)
	{
		String sPathFilenameIni = f.getPath();
		String sFilename = f.getName();
		final int [] nMode = new int [1];
		nMode[0] = 1;
		if(sFilename.endsWith( "xml" ) || sFilename.endsWith( "h5" ))
		{
			nMode[0] = showXMLsuspectedMessage();
			if(nMode[0] == 0 && sFilename.endsWith( "h5" ))
			{
				sPathFilenameIni = sPathFilenameIni.substring( 0, sPathFilenameIni.length() - 2 );
				sPathFilenameIni = sPathFilenameIni + "xml";
				String sFilenameh5 = sFilename;
				sFilename = sFilename.substring( 0, sFilename.length() - 2 );
				sFilename = sFilename + "xml";
				IJ.log( "Opening " + sFilename + " instead of " + sFilenameh5 + ".");
			}
				
		}
		String sPathFilename = sPathFilenameIni;
		bvb.showOverlayText( "Loading " + sFilename + ",\nplease wait...", 3000, TextPosition.CENTER );
		ExecutorService executor = Executors.newSingleThreadExecutor();
		executor.submit(() -> {
			final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = 
					bvb.spimDataWrapper.createSpimDataBDVorBF( sPathFilename, nMode[0], 
							nFrames -> askSwapZT( new File(sPathFilename).getName(), nFrames ) );
		    SwingUtilities.invokeLater(() -> 
		    {
		    	if(BVBSettings.bShowFileSizeDialog && nMode[0] == 1 )
		    		{ fileSizeWarningDialog(spimDataInfo.getA()); }
				//System.out.println(estimateSizeSingleTimeFrameInMB(spimDataInfo.getA()));
		    	bvb.addSpimData( spimDataInfo.getA(), spimDataInfo.getB() );
		    });
		});
		//let the thread end after loading
		executor.shutdown();
	}
	
	public void loadZarrDialog()
	{
		final String sBackEnd = resolveZarrBackend();
		if(sBackEnd == null)
			return;
		
		if(sBackEnd.equals( "N5Reader" ))
		{
			final N5OpenDialog dialog = new N5OpenDialog();
			dialog.openBVB(bvb);
			return;
		}
		// OME-Zarr FIJI plugin zarr-java backend
		
		// dialog for disk browsing and/or paste URI, similar to N5 reader but more simple
		OmeZarrSelectionDialog dialogURI = new OmeZarrSelectionDialog ();
		
		dialogURI.show();
		openZarrJavaBackend( dialogURI.finalURI );
	}
	
	/** opens N5/Zarr/OME-NGFF from a local path or URI using the backend from settings.
	 * For N5Reader backend shows dataset selection dialog with the location pre-filled. **/
	public void openZarr(final String location)
	{
		final String sBackEnd = resolveZarrBackend();
		if(sBackEnd == null)
			return;
		
		if(sBackEnd.equals( "N5Reader" ))
		{
			final N5OpenDialog dialog = new N5OpenDialog();
			dialog.openBVB(bvb, false, location);
			return;
		}
		openZarrJavaBackend( location );
	}
	
	/** returns OME-Zarr backend name according to settings 
	 * (or asks user), null if user cancelled **/
	String resolveZarrBackend()
	{
		String sBackEnd = "N5Reader";
		if(!OpenInBVBCommand.omeZarrInstalled())
		{
			if( BVBSettings.bShowInformAboutOMEZarrJava)
				showOmeZarrJavaInfo();			
		}
		else
		{
			if(BVBSettings.sOMEZarrBackend.equals( "Show dialog" )  )
			{
				sBackEnd = showOMEZarrBackendSelectionDialog();
			}
			else
			{
				sBackEnd = BVBSettings.sOMEZarrBackend;
			}
		}
		return sBackEnd;
	}
	
	/** opens OME-Zarr via zarr-java backend, location is a local path or URI **/
	void openZarrJavaBackend(final String location)
	{
		if(location == null  || location.isEmpty())
		{
			return;
		}
		URI uri = null;
		try
		{
			if (location.startsWith("http://") || location.startsWith("https://") || location.startsWith("file://")) {
				// Already a network URI or file URI
				uri = URI.create(location);
			} else {
				// It's a local file system path -> convert to file URI
				uri = new File(location).toURI();
			}
		}
		catch(Exception c)
		{
			IJ.error( "The given location does not appear to be an OME-Zarr dataset:\n" + location );
		}
		if ( uri == null )
		      return ;
		if ( !ZarrUtils.isZarr( uri ) )
		{
			IJ.error( "The given location does not appear to be an OME-Zarr dataset:\n" + uri  );
			return ;
		}

		try 
		{
			OmeZarrBVB.openURIZarrJavaBackend( bvb, uri);
		}
		catch(Exception e)
		{
			IJ.error("An error occured during OME-Zarr opening of " + uri.toString() + " via zarr-java backend.\n"
					+ "See console output for details.");
			System.err.println(e.toString());
		}
		
	}
	
	public void showOmeZarrJavaInfo()
	{
		JPanel pOMEZarrJavaInfo = new JPanel(new GridBagLayout());
		JLabel infoLabel = new JLabel(
			    "<html>Only N5Viewer library is available for opening OME-Zarr format.<br />" +
			    "Alternatively, you can consider <a href=\"https://github.com/BioImageTools/ome-zarr-fiji-java\">" +
			    "installing OME-Zarr Fiji java plugin</a></html>"
			);
		infoLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		infoLabel.addMouseListener(new MouseAdapter() {
		    @Override
		    public void mouseClicked(MouseEvent e) {
		        try {
		            Desktop.getDesktop().browse(new URI("https://github.com/BioImageTools/ome-zarr-fiji-java"));
		        } catch (IOException | URISyntaxException exc) {
		            exc.printStackTrace();
		        }
		    }
		});
		String[] options = {"OK"};
		JCheckBox cbShowAgain = new JCheckBox("Do not show this message again");
		cbShowAgain.setSelected( false );
		
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.insets = new Insets(8, 0, 8, 0);
		gbc.anchor = GridBagConstraints.WEST;

		// Add the single label containing the entire message
		pOMEZarrJavaInfo.add(infoLabel, gbc);

		gbc.gridy = 1;
		gbc.insets = new Insets(0, 0, 0, 0);
		gbc.anchor = GridBagConstraints.EAST;
		pOMEZarrJavaInfo.add(cbShowAgain, gbc);
		JOptionPane.showOptionDialog(null, pOMEZarrJavaInfo, "OME-Zarr opening library", 
				JOptionPane.PLAIN_MESSAGE, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
		BVBSettings.bShowInformAboutOMEZarrJava = !cbShowAgain.isSelected();
		Prefs.get( "BVB.bShowInformAboutOMEZarrJava", BVBSettings.bShowInformAboutOMEZarrJava );
	}
	
	String showOMEZarrBackendSelectionDialog()
	{
		String [] sBackEnds = new String [] {"OME-Zarr Fiji java", "N5Reader"};
		JPanel pOMEZarrBackend = new JPanel(new GridBagLayout());
		JComboBox<String> cbBackEnds = new  JComboBox<>(sBackEnds);
		GridBagConstraints gbc = new GridBagConstraints();
		
		JCheckBox cbShowAgain = new JCheckBox("Do not show this dialog again");
		cbShowAgain.setSelected( false );
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.insets = new Insets( 4, 0, 4, 0);
		pOMEZarrBackend.add( new JLabel("Please select OME-Zarr opening backend (library)"), gbc);
		gbc.gridy ++;
		pOMEZarrBackend.add( new JLabel("You can change it in the settings [F9]"), gbc);
		gbc.gridy ++;	
		pOMEZarrBackend.add( cbBackEnds, gbc);
		gbc.gridy ++;
		gbc.anchor = GridBagConstraints.WEST;
		pOMEZarrBackend.add( cbShowAgain, gbc);

		int reply = JOptionPane.showConfirmDialog(null, pOMEZarrBackend, "OME-Zarr reader library", 
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (reply == JOptionPane.OK_OPTION) 
		{
			String sBackend = ( String ) cbBackEnds.getSelectedItem();
			if( cbShowAgain.isSelected())
			{
				BVBSettings.sOMEZarrBackend = sBackend ;
				Prefs.set( "BVB.sOMEZarrBackend", BVBSettings.sOMEZarrBackend );
			}
			return ( String ) cbBackEnds.getSelectedItem();
		}
		return null;
	}
	
	public void loadImagePlus()
	{	
		final ImagePlus impFIJI;
		try
		{
			impFIJI = IJ.getImage();
		}
		catch(RuntimeException exc)
		{
			return;
		}
		
		if (impFIJI.getType() != ImagePlus.GRAY8 && impFIJI.getType() != ImagePlus.GRAY16 && impFIJI.getType() != ImagePlus.GRAY32 ) 
		{
		    IJ.error("Only 8-, 16- or 32-bit grayscale images are currently supported.");
		    return;
		}
		final boolean bSwapZT = impFIJI.getNSlices() == 1 && impFIJI.getNFrames() > 1
				&& askSwapZT( impFIJI.getTitle(), impFIJI.getNFrames() );
		final ImagePlus imp = bSwapZT ? ImagePlusToSpimDataBvv.swapZT( impFIJI ) : impFIJI;
		bvb.showOverlayText( "Loading " + imp.getTitle() + ",\nplease wait...", 3000, TextPosition.CENTER );

		ExecutorService executor = Executors.newSingleThreadExecutor();
		executor.submit(() -> {
			final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = 
					bvb.spimDataWrapper.createSpimDataImagePlus(imp);
		    SwingUtilities.invokeLater(() -> 
		    {
		    	if(BVBSettings.bShowFileSizeDialog)
		    		fileSizeWarningDialog(spimDataInfo.getA());
		    	//System.out.println(estimateSizeSingleTimeFrameInMB(spimDataInfo.getA()));
		    	bvb.addSpimData( spimDataInfo.getA(), spimDataInfo.getB() );
		    });
		});
		//let the thread end after loading
		executor.shutdown();
	}
	
	/** asks whether an image with a single z-plane and nFrames time points is a z-stack, 
	 * returns true to swap Z and T. Can be called from any thread. **/
	static boolean askSwapZT(final String sName, final int nFrames)
	{
		if(!SwingUtilities.isEventDispatchThread())
		{
			final boolean [] bSwap = new boolean [1];
			try
			{
				SwingUtilities.invokeAndWait( () -> bSwap[0] = askSwapZT( sName, nFrames ) );
			}
			catch ( Exception e )
			{
				return false;
			}
			return bSwap[0];
		}
		final String sMessage = sName + "\nhas a single Z plane and " + nFrames + " time points. It could be a 3D stack.\n\n"
				+ "Do you want to swap Z and T?";
		final String[] sOptions = { "Swap Z and T (3D)", "Keep as time series (2D)" };
		return JOptionPane.showOptionDialog( null, sMessage, "Z stack or time series?", JOptionPane.YES_NO_OPTION, 
				JOptionPane.QUESTION_MESSAGE, null, sOptions, sOptions[0] ) == JOptionPane.YES_OPTION;
	}
	
	int showXMLsuspectedMessage()
	{
		
		if (JOptionPane.showConfirmDialog(null, "Looks like you are opening XML file with BioFormats.\n"
				+ "If it is BDV XML, only one resolution level will be available.\nDo you want to open it in full multi-res mode instead?", "Loading sources",
		        JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
		    return 0;
		} 
		return 1;
		
	}
	
	void fileSizeWarningDialog(final AbstractSpimData< ? > spimData)
	{
		//loading failed, nothing to warn about
		if(spimData == null)
			return;
		String sReason = "";
		final int nDatasetSize = estimateSizeSingleTimeFrameInMB(spimData);
		final String sDatasetSizeGB = Integer.toString((int)Math.round( nDatasetSize/1000. ));

		if(nDatasetSize >= 4000)
		{
			sReason = " is pretty large ("+ sDatasetSizeGB +" GB).</html>";
		}
		if(nDatasetSize >= BVVSettings.maxCacheSizeInMB)
		{
			sReason = " size ("+Integer.toString( nDatasetSize )+") MB<br />is larger than available GPU memory ("+Integer.toString( BVVSettings.maxCacheSizeInMB )+" MB).</html>";
		}
		if(!sReason.equals( "" ))
		{
			JPanel pWarning = new JPanel(new GridBagLayout());
		
			String message  = "<html>Looks like the loaded dataset"+ sReason;
					
			String[] options = {"OK"};
			
			JCheckBox cbShowAgain = new JCheckBox("Do not show this message again");
			cbShowAgain.setSelected( false );
			
			JLabel hyperlink = new JLabel("converting it to multi-res BDV/XML");
			hyperlink.setForeground(Color.BLUE.darker());
			hyperlink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			hyperlink.addMouseListener(new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) 
				{
					try
					{
						Desktop.getDesktop().browse(new URI("https://github.com/UU-cellbiology/bigvolumebrowser/wiki/Load-volumetric-data#loading-large-files"));
					}
					catch ( IOException | URISyntaxException exc )
					{
						exc.printStackTrace();
					}

				}
			});
			
			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(8,0,8,0);
			gbc.gridx = 0;
			gbc.gridy = 0;
			pWarning.add( new JLabel(message), gbc );
			gbc.insets = new Insets(0,0,0,0);
			gbc.gridy++;
			pWarning.add( new JLabel("For a smooth browsing experience, we recommend"), gbc );
			gbc.gridy++;
			pWarning.add( hyperlink, gbc );
			gbc.gridy++;
			gbc.insets = new Insets(8,0,8,0);
			gbc.anchor = GridBagConstraints.EAST;
			pWarning.add( cbShowAgain, gbc );
			
			JOptionPane.showOptionDialog(null, pWarning, "Loading large file warning", 
					JOptionPane.PLAIN_MESSAGE, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
			BVBSettings.bShowFileSizeDialog = !cbShowAgain.isSelected();
			Prefs.get( "BVB.bShowFileSizeDialog", BVBSettings.bShowFileSizeDialog );
		}
	}
	
	int estimateSizeSingleTimeFrameInMB(final AbstractSpimData< ? > spimData)
	{
		final BasicImgLoader imgLoader = spimData.getSequenceDescription().getImgLoader();
		long nNumberChannels = spimData.getSequenceDescription().getViewSetups().size();
		RandomAccessibleInterval< ? > rai = imgLoader.getSetupImgLoader( 0 ).getImage( 0 );
		final long [] dims = rai.dimensionsAsLongArray();
		Object type = rai.getType();
		int nBytesCoeff = 0;
		if(type instanceof UnsignedByteType)
			nBytesCoeff = 1;
		if(type instanceof UnsignedShortType)
			nBytesCoeff = 2;
		if(type instanceof Float)
			nBytesCoeff = 4;
		long lSize = dims[0] * dims[1] *dims[2] * nNumberChannels * nBytesCoeff;
		return (int)Math.round( lSize /(1024.0 * 1024.0) );
	}
}
