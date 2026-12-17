package de.mpa.io;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

import de.mpa.client.Client;

/**
 * This class holds the I/O-read functionality for Mascot generic files.
 * 
 * @author Thilo Muth
 * @author Alexander Behne
 */
public class MascotGenericFileReader extends InputFileReader {

    /**
     * This String holds the run identification for this mergefile.
     */
    protected String runName = null;

    /**
     * This String holds the comments located on top of the MascotGenericMergeFile.
     */
    protected String comments = null;
    
    /**
     * This file stream will be used to read from the specified mergefile.
     */
    protected RandomAccessFile raf;

	/**
	 * List of registered property change listeners.
	 */
	private List<PropertyChangeListener> listeners = new ArrayList<PropertyChangeListener>();
	
	public void addPropertyChangeListener(PropertyChangeListener listener) {
		listeners.add(listener);
	}
	
	public void removePropertyChangeListener(PropertyChangeListener listener) {
		listeners.remove(listener);
	}
	
	private void fireProgressMade(long oldProgress, long newProgress) {
		for (PropertyChangeListener listener : listeners) {
			listener.propertyChange(new PropertyChangeEvent(this, "progress", oldProgress, newProgress));
		}
	}

    /**
     * Enum to determine behavior on creation of reader.
     */
    public enum LoadMode {
    	LOAD,
    	SURVEY,
    	NONE;
    }
    
	/**
     * This constructor opens the specified mergefile and maps it to memory.
     *
     * @param mgfFile The input MGF file
     * @throws java.io.IOException when the file could not be read.
     */
    public MascotGenericFileReader(File file) throws IOException {
    	this(file, LoadMode.LOAD);
    }
        
    /**
     * This constructor opens the specified mergefile and optionally maps it to memory.
     *
     * @param mgfFile The input MGF file
     * @param doLoad Boolean to determine whether to auto-load the specified file.
     * @throws java.io.IOException when the file could not be read.
     */
	public MascotGenericFileReader(File file, LoadMode mode) throws IOException {
		super(file);
        this.raf = new RandomAccessFile(file, "r");
        
        // Register property change listener.
        this.addPropertyChangeListener(new PropertyChangeListener() {
			@Override
			public void propertyChange(PropertyChangeEvent pce) {
				if (pce.getPropertyName() == "progress") {
					Client client = Client.getInstance();
					if (client != null) {
						client.firePropertyChange("progress", pce.getOldValue(), pce.getNewValue());
					}
				}
			}
		});
        
        if (mode == LoadMode.LOAD) {
        	this.load();
        } else if (mode == LoadMode.SURVEY) {
        	this.survey();
        }
	}

	/**
     * This method loads the specified file in this MergeFileReader.
     *
     * @throws java.io.IOException when the loading operation failed.
     */
    public void load() throws IOException {
        spectrumFiles = new ArrayList<MascotGenericFile>();
    	spectrumPositions = new ArrayList<Long>();

        // First parse the header.
        // First (non-empty?) line can be CHARGE= --> omit it if present.
        // Next up are comment blocks.
        // First non-empty comment line is raw filename (fully qualified).
        // Second non-empty comment line holds the run title.
        // Rest holds additional info which will be stored in the 'iComments' variable.
        // First comment line without spaces after the '###' is part of the first spectrum.
        String line = null;
        int commentLineCounter = 0;
        int lineCounter = 0;
        long oldPos = 0L;
        long newPos = 0L;
        
        if (newlineCharCount == 0) {
        	newlineCharCount = determineNewlineCharCount();
        }
        
        int spectrumCounter = 0;
        boolean inSpectrum = false;
        StringBuffer tempComments = new StringBuffer();
        StringBuffer spectrum = new StringBuffer();
        // Cycle the file.
        boolean runnameNotYetFound = true;
        while ((line = raf.readLine()) != null) {
        	lineCounter++;
        	newPos = raf.getFilePointer();
            line = line.trim();
            // Skip empty lines and file-level charge statement.
            if (line.equals("") || (lineCounter == 1 && line.startsWith("CHARGE"))) {
                continue;
            } else if (line.startsWith("#") && !inSpectrum) {
                // Comment lines.
            	
                // First strip off the comment markings in a new String ('cleanLine').
                String cleanLine = this.cleanCommentMarks(line);
                // If cleanLine trimmed is empty String, it's an empty comment line
                // and therefore skipped without counting.
                String cleanLineTrimmed = cleanLine.trim();
                if (cleanLineTrimmed.equals("")) {
                    continue;
                } else if (cleanLine.startsWith(" ") || cleanLine.startsWith("\t")) {
                    // If it is not empty String, yet starts with a space (note that we verify
                    // using the untrimmed cleanLine!), it is a header
                    // comment, so we start by counting it!
                    commentLineCounter++;
                    // See if it is the second non-empty comment line.
                    if (runnameNotYetFound && commentLineCounter >= 2 && cleanLineTrimmed.indexOf("Instrument:") < 0 && cleanLineTrimmed.indexOf("Manufacturer:") < 0) {
                        // This line contains the run name.
                        this.runName = cleanLineTrimmed;
                        runnameNotYetFound = false;
                    }
                    // Every non-empty comment line is added to the tempComments
                    // StringBuffer, the contents of which are afterwards copied into
                    // the 'iComments' variable.
                    tempComments.append(line + "\n");
                } else {
                    // Spectrum comment. Start a new Spectrum!
                	fireProgressMade(oldPos, newPos);
                    this.spectrumPositions.add(oldPos);
                    inSpectrum = true;
                    spectrum.append(line + "\n");
                }
            } else if (inSpectrum) {
                // Not an empty line, not an initial charge line, not a comment line and inside a spectrum.
                // It could be 'BEGIN IONS', 'END IONS', 'TITLE=...', 'PEPMASS=...',
                // in-spectrum 'CHARGE=...' or, finally, a genuine peak line.
                // Whatever it is, add it to the spectrum StringBuffer.
            	
                // Adding this line to the spectrum StringBuffer.
                spectrum.append(line + "\n");
                // See if it was an 'END IONS', in which case we stop being in a spectrum.
                if (line.startsWith("END")) {
                    // End detected. Much to do!
                    // Reset boolean.
                    inSpectrum = false;
                    // Increment the spectrumCounter by one.
                    spectrumCounter++;
                    // Create a filename for the spectrum, based on the filename of the mergefile, with
                    // an '_[spectrumCounter]' before the extension (e.g. myParent.mgf --> myParent_1.mgf).
                    String spectrumFilename = this.createSpectrumFilename(spectrumCounter);
                    // Parse the contents of the spectrum StringBuffer into a MascotGenericFile.
                    MascotGenericFile mgf = new MascotGenericFile(spectrumFilename, spectrum.toString());
                    // Add it to the collection of SpectrumFiles.
                    this.spectrumFiles.add(mgf);
                    // Reset the spectrum StringBuffer.
                    spectrum = new StringBuffer();
                }
            } else if (line.startsWith("BEGIN")) {
                // If we're not in a spectrum, see if the line is 'BEGIN IONS', which marks the begin of a spectrum!
            	fireProgressMade(oldPos, newPos);
                this.spectrumPositions.add(oldPos);
                inSpectrum = true;
                spectrum.append(line + "\n");
            }
            oldPos = newPos;
        }
        // Initialize the comments.
        this.comments = tempComments.toString();

        // If we do not have a run name by now, we just take the filename, minus the extension.
        if (this.runName == null) {
            // See if there is an extension,
            // and if there isn't, just take the filename as-is.
            int location = getFilename().lastIndexOf(".");
            if (location > 0) {
                runName = getFilename().substring(0, location);
            } else {
                runName = getFilename();
            }
        }

        // Fire final progress event
        fireProgressMade(-1L, newPos);
    }
    
    /**
     * Method to determine linebreak format.
     * 
     * @return amount of line-breaking characters per line
     */
    private int determineNewlineCharCount() {
    	int res = 0;
    	try {
            BufferedReader br = new BufferedReader(new FileReader(file));
            int character;
            boolean eol = false;
            while ((character = br.read()) != -1) {
            	if ((character == 13) || (character == 10)) {	// 13 = carriage return '\r', 10 = newline '\n'
            		res++;
            		eol = true;
            	} else if (eol) {
            		break;
            	}
            }
            br.close();
		} catch (Exception e) {
			e.printStackTrace();
		}
    	
		return res;
	}

    /**
     * This method browses the specified file and stores the positions of any spectrum blocks it encounters.
     * 
     * @throws java.io.IOException when the loading operation failed.
     */
    public void survey() throws IOException {
    	spectrumPositions = new ArrayList<Long>();

        String line = null;
        int lineCounter = 0;
        long oldPos = 0L;
        long newPos = 0L;
        
        if (newlineCharCount == 0) {
        	newlineCharCount = determineNewlineCharCount();
        }

        boolean inSpectrum = false;
        
//        // Cycle the file.
//        while ((line = raf.readLine()) != null) {
//            lineCounter++;
//            oldPos = newPos;
//            newPos = raf.getFilePointer();
//            
////            line = line.trim();
////            
////            // Skip empty lines and file-level charge statement.
////            if (line.equals("") || (lineCounter == 1 && line.startsWith("CHARGE"))) {
////                continue;
////            } else if (line.startsWith("#") && !inSpectrum) {            	
////                String cleanLine = this.cleanCommentMarks(line);
////                String cleanLineTrimmed = cleanLine.trim();
////                if (cleanLineTrimmed.equals("")) {
////                	// Empty comment
////                    continue;
////                } else if (cleanLine.startsWith(" ") || cleanLine.startsWith("\t")) {
////                	// Header comment
////                    continue;
////                } else {
////                    // Spectrum comment, start a new Spectrum!
////                    fireProgressMade(oldPos, newPos);
////                    this.spectrumPositions.add(oldPos);
////                    inSpectrum = true;
////                }
////            } else if (inSpectrum) {
////				if (line.startsWith("END")) {
////					inSpectrum = false;
////				}
////            } else if (line.startsWith("BEGIN")) {
////                fireProgressMade(oldPos, newPos);
////                this.spectrumPositions.add(oldPos);
////            }
//        }
        
		// Instantiate forward-only buffered reader for lightning-fast parsing
		// to determine spectrum positions
        BufferedReader br = new BufferedReader(new FileReader(file));
        // Read file line by line
        while ((line = br.readLine()) != null) {
        	// Keep track of line number and byte position
        	lineCounter++;
        	oldPos = newPos;
        	newPos += line.getBytes().length + newlineCharCount;
        	
        	line = line.trim();

        	// Skip empty lines and file-level charge statement
        	if (line.isEmpty() || (lineCounter == 1 && line.startsWith("CHARGE"))) {
        		continue;
        	} else if (line.startsWith("#") && !inSpectrum) {            	
        		String cleanLine = this.cleanCommentMarks(line);
        		String cleanLineTrimmed = cleanLine.trim();
        		if (cleanLineTrimmed.isEmpty()) {
        			// Empty comment
        			continue;
        		} else if (cleanLine.startsWith(" ") || cleanLine.startsWith("\t")) {
        			// Header comment
        			continue;
        		} else {
        			// Spectrum comment detected, start a new Spectrum
        			fireProgressMade(oldPos, newPos);
        			this.spectrumPositions.add(oldPos);
        			inSpectrum = true;
        		}
        	} else if (inSpectrum) {
        		if (line.startsWith("END")) {
        			// End of spectrum reached
        			inSpectrum = false;
        		}
        	} else if (line.startsWith("BEGIN")) {
        		// New spectrum found, store byte position of start of line
        		fireProgressMade(oldPos, newPos);
        		this.spectrumPositions.add(oldPos);
        	}
		}
        
        br.close();
        // Fire final progress event
        fireProgressMade(oldPos, newPos);
	}
    
    /**
     * Titles of all complete spectra found by {@link #index()}.
     */
    private List<String> spectrumTitles;

    /**
     * Returns the spectrum titles collected by {@link #index()}.
     * @return the titles in file order, or <code>null</code> if the file has not been indexed.
     */
    public List<String> getSpectrumTitles() {
    	return spectrumTitles;
    }

    /**
     * Quickly indexes the file in a single buffered pass, storing the byte
     * offsets and titles of all spectra without parsing any peaks. Offsets
     * and titles are equivalent to those produced by {@link #load()}.
     * 
     * @throws java.io.IOException when the file could not be read.
     */
    public void index() throws IOException {
    	spectrumPositions = new ArrayList<Long>();
    	spectrumTitles = new ArrayList<String>();
    	
    	final int bufSize = 1 << 16;
    	final long progressStep = 1L << 20;
    	byte[] buf = new byte[bufSize];
    	byte[] line = new byte[256];
    	int lineLen = 0;
    	long lineStart = 0L;
    	long pos = 0L;
    	long lastProgress = 0L;
    	int lineCounter = 0;
    	boolean inSpectrum = false;
    	String title = null;
    	
    	InputStream is = new FileInputStream(file);
    	try {
    		int read;
    		boolean eof = false;
    		while (!eof) {
    			read = is.read(buf);
    			if (read < 0) {
    				// Flush a last line lacking a terminating newline
    				read = 1;
    				buf[0] = '\n';
    				eof = true;
    				if (lineLen == 0) {
    					break;
    				}
    			}
    			for (int i = 0; i < read; i++) {
    				byte b = buf[i];
    				pos++;
    				if (b != '\n') {
    					if (lineLen == line.length) {
    						line = java.util.Arrays.copyOf(line, lineLen * 2);
    					}
    					line[lineLen++] = b;
    					continue;
    				}
    				// Complete line found, determine its trimmed extent
    				lineCounter++;
    				int start = 0, end = lineLen;
    				while (start < end && line[start] <= ' ') start++;
    				while (end > start && line[end - 1] <= ' ') end--;
    				int len = end - start;
    				
    				if (len == 0 || (lineCounter == 1 && startsWith(line, start, end, "CHARGE"))) {
    					// skip empty lines and file-level charge statement
    				} else if (!inSpectrum && line[start] == '#') {
    					int s = start;
    					while (s < end && line[s] == '#') s++;
    					// Only a non-empty comment not starting with whitespace opens a spectrum
    					if (s < end && line[s] > ' ') {
    						spectrumPositions.add(lineStart);
    						inSpectrum = true;
    						title = null;
    					}
    				} else if (inSpectrum) {
    					if (startsWith(line, start, end, "END")) {
    						inSpectrum = false;
    						spectrumTitles.add((title != null) ? title
    								: createSpectrumFilename(spectrumTitles.size() + 1));
    					} else if (title == null && startsWith(line, start, end, "TITLE")) {
    						int eq = start;
    						while (eq < end && line[eq] != '=') eq++;
    						if (eq < end) {
    							title = new String(line, eq + 1, end - eq - 1,
    									java.nio.charset.StandardCharsets.ISO_8859_1);
    						}
    					}
    				} else if (startsWith(line, start, end, "BEGIN")) {
    					spectrumPositions.add(lineStart);
    					inSpectrum = true;
    					title = null;
    				}
    				lineLen = 0;
    				lineStart = pos;
    			}
    			if (pos - lastProgress >= progressStep) {
    				fireProgressMade(lastProgress, pos);
    				lastProgress = pos;
    			}
    		}
    	} finally {
    		is.close();
    	}
    	fireProgressMade(lastProgress, pos);
    }

    private static boolean startsWith(byte[] line, int start, int end, String prefix) {
    	int n = prefix.length();
    	if (end - start < n) {
    		return false;
    	}
    	for (int i = 0; i < n; i++) {
    		if (line[start + i] != prefix.charAt(i)) {
    			return false;
    		}
    	}
    	return true;
    }
    
    /**
     * This method closes the reader's file stream.
     * 
     * @throws java.io.IOException when the closing operation failed.
     */
    public void close() throws IOException {
    	raf.close();
    }

    /**
     * This method strips a line of its prefixed '#' markings. Note that no trimming is performed.
     *
     * @param commentLine String with the comment line to strip prefixed '#'-ings from.
     * @return String with the comment line minus the prefixed '#'-ings.
     */
    protected String cleanCommentMarks(String commentLine) {
        StringBuffer result = new StringBuffer(commentLine);
        while (result.length() > 0 && result.charAt(0) == '#') {
            result.deleteCharAt(0);
        }
        return result.toString();
    }

    /**
     * This method creates a filename for an individual spectrum, based on the filename of the mergefile (in variable
     * 'iFilename'), with an '_[aNumber]' spliced in before the extension (eg., myParent.mgf --> myParent_1.mgf).
     *
     * @param number int with the number to splice into the filename.
     * @return String with a filename for this spectrum file.
     */
    protected String createSpectrumFilename(int number) {
    	String filename = getFilename();
        int extensionStart = filename.lastIndexOf(".");
        return filename.substring(0, extensionStart) + "_" + number + filename.substring(extensionStart);
    }

	@Override
	public MascotGenericFile loadSpectrum(int index) throws IOException {
		long pos1 = spectrumPositions.get(index);
		long pos2;
		index++;
		if (index < spectrumPositions.size()) {
			pos2 = spectrumPositions.get(index);
		} else {
			pos2 = file.length();
		}
		return loadSpectrum(index, pos1, pos2);
	}

	@Override
	public MascotGenericFile loadSpectrum(int index, long pos1, long pos2)
			throws IOException {

    	// Skip to specified line
    	raf.seek(pos1);
    	
    	// Prepare byte buffer
    	int len = (int) (pos2 - pos1);
    	byte[] bytes = new byte[len];
    	
    	// Store file contents into buffer
    	int res = raf.read(bytes);
    	
    	// Throw exceptions when number of bytes read do not match
    	if (res != len) {
    		if (res < 0) {
    			throw new IOException("End of file has been reached prematurely.");
    		} 
    		throw new IOException("Less bytes were read than expected.");
    	}
    	
    	// Generate MGF from buffered bytes (interpreted as String)
    	MascotGenericFile mgf = new MascotGenericFile(createSpectrumFilename(index), new String(bytes));
    	
		return mgf;
	}
}
