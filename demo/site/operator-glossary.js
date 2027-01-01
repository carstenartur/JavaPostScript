// SPDX-License-Identifier: MIT
// Original help for representative operand forms. PLRM (third edition) §8.2.
// The left side of each stack effect is read bottom to top. Unchanged prefixes
// are omitted. Procedures may leave other objects on the stack.
const help = new Map();
function entry(names, effect, text, java) {
  for (const name of names.split(' ')) help.set(name, {effect, text, java});
}
entry('dup','a → a a','Copy the top entry. Both references to a composite still share its contents.',
  'duplicate() copies the numeric slot and object reference into a new position.');
entry('exch','a b → b a','Swap the top two entries, even if they display the same value.',
  'exchange() swaps matching positions in the number and reference arrays.');
entry('pop','a → —','Discard one entry. Other references to the same object stay valid.',
  'discard() removes one slot from OperandStack.');
entry('copy','a₁ … aₙ n → a₁ … aₙ a₁ … aₙ','Duplicate a group without reversing it. Composite operands select a different form that copies into a destination.');
entry('roll','a b c 3 1 → c a b','Rotate a group by a signed shift. A shift of +1 moves the top entry to the bottom of the group.',
  'roll() reduces the shift modulo the group size, then reverses three ranges.');
entry('index','… a b 1 → … a b a','Copy an entry by depth. The top entry has index zero after removing the index.',
  'copySlot() copies the slot at size − 1 − depth after a bounds check.');
entry('clear','… → —','Discard the entire operand stack.');
entry('count','… → … depth','Push the number of operands already present.');
entry('mark [','— → mark','Place a marker below a group of operands.');
entry(']','mark items… → array','Collect the items above the most recent mark in their original order.');
entry('<<','— → mark','Start collecting dictionary entries.');
entry('>>','mark key value … → dict','Create a dictionary from pairs collected above the mark.');
entry('counttomark','mark … → mark … count','Count entries above the nearest mark.');
entry('cleartomark','mark … → —','Remove the nearest mark and everything above it.');
for (const [name, sign, text] of [
  ['add','+','Add two numbers.'],['sub','−','Subtract the top number from the one below it.'],
  ['mul','×','Multiply two numbers.'],['div','÷','Divide a by b. Even an exact quotient is a real number.']
]) entry(name,'a b → a '+sign+' b', text, 'binary() pops b first, then a.'+(name==='div'?' forceReal preserves the real result type.':''));
entry('idiv','a b → integer','Divide integers and truncate the quotient toward zero.');
entry('mod','a b → remainder','Keep the remainder after integer division.');
entry('exp','base power → real','Raise the base to the given power.');
entry('atan','y x → angle','Find the direction of vector (x, y) in degrees.');
for (const [name, text] of [
  ['abs','Return the magnitude.'],['neg','Change the sign.'],['sqrt','Take a nonnegative square root.'],
  ['sin','Take the sine of an angle in degrees.'],['cos','Take the cosine of an angle in degrees.'],
  ['floor','Round down.'],['ceiling','Round up.'],['truncate','Remove the fractional part.'],
  ['round','Choose the nearest integer value. Halfway cases round toward positive infinity.'],
  ['ln','Take the natural logarithm.'],['log','Take the base-10 logarithm.']
]) entry(name,'number → number',text);
entry('rand','— → integer','Advance the random generator and return a nonnegative value.');
entry('srand','integer → —','Seed the random generator.');
entry('rrand','— → integer','Read the current random generator state.');
for (const [op, relation] of Object.entries({eq:'=',ne:'≠',lt:'<',le:'≤',gt:'>',ge:'≥'}))
  entry(op,'a b → boolean','Test whether a '+relation+' b.');
entry('and or xor','a b → result','Combine two booleans logically or two integers bit by bit.');
entry('not','value → result','Complement a boolean or the bits of an integer.');
entry('bitshift','integer shift → integer','Move bits left for a positive shift or right for a negative shift.');
entry('true false','— → boolean','Push the named boolean value.');
entry('null','— → null','Push a null value.');
entry('type','object → name','Identify the operand type, such as integertype or arraytype.');
entry('cvi','value → integer','Convert to an integer, truncating a fractional part.');
entry('cvr','value → real','Convert a number or a numeric string to a real.');
entry('cvn','string → name','Make a name from the bytes of a string.');
entry('cvs','value buffer → substring','Write a text representation and return the used part of the buffer.');
entry('cvrs','number base buffer → substring','Format a number in the selected radix.');
entry('cvx','object → executable','Give the result executable interpretation. A later execution can treat data as code.');
entry('cvlit','object → literal','Make a literal result for use as data.');
entry('rcheck wcheck xcheck','object → boolean','Test read permission, write permission or the executable attribute, respectively.');
entry('readonly','object → object','Remove write permission from the returned object.');
entry('noaccess','object → object','Return the object with all access removed.');
entry('executeonly','object → object','Allow execution while restricting inspection and modification.');
entry('dict','capacity → dict','Allocate a dictionary. Use begin to put it on the lookup stack.',
  'The VM fixes the requested capacity for the Level 1 profile.');
entry('begin','dict → —','Search this dictionary first and direct new definitions to it.',
  'enter() receives the popped dictionary reference.');
entry('end','— → —','Pop one dictionary. Names underneath it may become visible again.',
  'The interpreter checks the base dictionary count before calling leave().');
entry('def','key value → —','Write a binding in the current dictionary.',
  'The interpreter checks write permission on currentDictionary() before calling putDictionary().');
entry('store','key value → —','Update the first matching binding or define the key in the current dictionary.');
entry('load','key → value','Look up a value without executing it.');
entry('where','key → dict true | false','Locate the first dictionary containing a key. An absent key produces only false.',
  'containing() finds the dictionary. A miss pushes only false.');
entry('known','dict key → boolean','Test membership in this dictionary only.');
entry('undef','dict key → —','Remove a key from the specified dictionary.');
entry('currentdict','— → dict','Return the top dictionary, where def writes.');
entry('countdictstack','— → count','Read the number of active dictionaries.');
entry('dictstack','array → subarray','Write the active dictionaries into the supplied array, starting at the bottom.');
entry('cleardictstack','— → —','Remove user-pushed dictionaries, retaining the permanent ones.');
entry('systemdict','— → dict','Access built-in definitions.');
entry('userdict','— → dict','Access the initial destination for user definitions.');
entry('globaldict shareddict','— → dict','Access the global dictionary.');
entry('errordict','— → dict','Look up the procedures used to handle interpreter errors.');
entry('$error','— → dict','Access the dictionary that records error context.');
entry('array','size → array','Allocate an array initialized with null values.');
entry('string','size → string','Allocate a mutable byte string filled with zeros.');
entry('length','object → count','Count elements, bytes or entries, depending on the operand.');
entry('maxlength','dict → capacity','Read the dictionary capacity.');
entry('aload','array → elements… array','Unpack array elements and put the original array back on top.');
entry('astore','elements… array → array','Fill an array from the operands underneath it.');
entry('get','container key → value','Read a dictionary key or an element by zero-based index.');
entry('put','container key value → —','Write a value into the container. Other aliases may see the same change.');
entry('getinterval','object start length → view','Return an array or string interval sharing its source storage.');
entry('putinterval','target start source → —','Overwrite a range of the target with the source elements.');
entry('search','string pattern → after match before true | string false','Split at the first matching occurrence.');
entry('anchorsearch','string pattern → after match true | string false','Match only at the beginning of the string.');
entry('bind','procedure → procedure','Replace eligible executable names with their current operators. Later definitions may no longer affect these calls.');
entry('exec','object → …','Run an object according to its executable attribute.');
entry('if','boolean procedure → …','Run the procedure only when the condition is true.',
  'controlProcedure() validates the procedure before the condition is popped.');
entry('ifelse','boolean onTrue onFalse → …','Run one of two procedures according to the condition.',
  'The false branch is popped first. Only the chosen branch enters runProcedure().');
entry('for','first increment limit procedure → …','Pass each loop value to the procedure, including the limit if reached.');
entry('repeat','n procedure → …','Run a procedure n times without pushing a loop counter.',
  'The interpreter checks the count and charges a tick before each runProcedure() call.');
entry('loop','procedure → …','Run a procedure repeatedly until control leaves the loop.');
entry('forall','collection procedure → …','Visit each element, or each dictionary key and value.');
entry('exit','— → —','Leave the innermost active loop.');
entry('stopped','object → … boolean','Run an object and indicate whether a stop was caught.');
entry('stop','— → …','Transfer control to an enclosing stopped context.');
entry('countexecstack','— → count','Count execution-stack objects, including pending work.');
entry('execstack','array → subarray','Copy execution-stack objects to the supplied array.');
entry('save','— → save','Create a VM restoration point. Keep the returned object for restore.');
entry('restore','save → —','Roll back VM changes covered by the saved state. Check for invalidated references.');
entry('setglobal setshared','boolean → —','Choose global or local storage for subsequent VM allocations.',
  'Both spellings call allocationMode() with the popped boolean.');
entry('currentglobal currentshared','— → boolean','Check whether new objects go into global VM.',
  'Both spellings read the globalAllocation flag.');
entry('gcheck scheck','object → boolean','Test whether an object can be stored in global VM.',
  'Both spellings call canStoreGlobally() on the popped object.');
entry('vmstatus','— → depth used capacity','Inspect the save depth and VM usage.');
entry('gsave','— → —','Push a copy of the graphics state, including path and clipping state.',
  'The graphics save also records the current font selection in savedFonts.');
entry('grestore','— → —','Restore saved graphics parameters. Existing marks remain on the page.',
  'restoreGraphics() coordinates graphics state with VM save boundaries.');
entry('grestoreall','— → —','Restore graphics state to the current save boundary.');
entry('gstate','— → state','Create a graphics state object from the current settings.');
entry('currentgstate','state → state','Write the current graphics state into an existing state object.');
entry('setgstate','state → —','Install a graphics state from an object.');
entry('clipsave','— → —','Save just the current clipping path.');
entry('cliprestore','— → —','Recover a saved clipping path.');
entry('newpath','— → —','Discard the current path and its current point.',
  'GraphicsState.clear() discards the path.');
entry('moveto','x y → —','Set the start of a new subpath in user coordinates.',
  'PathOperators pops y first, then x, and calls graphics.move(x,y).');
entry('lineto','x y → —','Append a straight segment from the current point to (x, y).',
  'PathOperators pops y first, then x, and calls graphics.line(x,y).');
entry('rmoveto','dx dy → —','Start a new subpath relative to the current point.');
entry('rlineto','dx dy → —','Append a line given by a displacement from the current point.');
entry('curveto','x₁ y₁ x₂ y₂ x₃ y₃ → —','Append a cubic Bézier segment using two control points and an endpoint.',
  'PathOperators pops the endpoint first, then the second and first control points.');
entry('rcurveto','dx₁ dy₁ dx₂ dy₂ dx₃ dy₃ → —','Append a cubic curve using offsets from the original current point.');
entry('arc arcn','cx cy radius start end → —','Append a circular arc in degrees. arc increases the angle and arcn decreases it.',
  'Both use graphics.arc() with a direction flag and the remaining work budget.');
entry('arct','x₁ y₁ x₂ y₂ radius → —','Join two directions with a tangent arc.');
entry('arcto','x₁ y₁ x₂ y₂ radius → tx₁ ty₁ tx₂ ty₂','Append a tangent arc and return both points of tangency.');
entry('closepath','— → —','Connect the current subpath to its start.');
entry('currentpoint','— → x y','Read the current point in user coordinates.');
entry('pathbbox','— → x₀ y₀ x₁ y₁','Compute user-space bounds for the current path.');
entry('reversepath','— → —','Reverse the travel direction of each subpath.');
entry('flattenpath','— → —','Approximate curves in the current path with line segments.');
entry('clip eoclip','— → —','Intersect the clip with the path using respectively nonzero winding or even-odd inclusion. The path remains available.');
entry('clippath','— → —','Set the current path to the clipping boundary.');
entry('initclip','— → —','Restore the initial clipping path.');
entry('stroke','— → —','Paint the path using the current line settings, then clear the path.',
  'paintCurrent() receives the STROKE mode and the execution depth.');
entry('strokepath','— → —','Replace the path with its stroke outline without painting.');
entry('fill eofill','— → —','Paint the path interior and clear it. fill uses nonzero winding, eofill uses even-odd inclusion.',
  'paintCurrent() selects FILL or EVEN_ODD_FILL from the opcode.');
entry('rectfill','x y width height → —','Fill a rectangle with the current color. An array can describe several rectangles.',
  'The paint dispatcher calls paintRectangles with the FILL operation.');
entry('rectstroke','x y width height → —','Stroke a rectangle using the current line parameters.',
  'The paint dispatcher calls paintRectangles with the STROKE operation.');
entry('rectclip','x y width height → —','Intersect the current clipping area with a rectangle.');
entry('shfill','shading → —','Paint a shading within the current clip.',
  'PatternOperators checks for a dictionary before calling shadings.shade().');
entry('matrix','— → matrix','Allocate a six-element identity matrix.');
entry('identmatrix','matrix → matrix','Store identity coefficients in the supplied matrix.');
entry('currentmatrix','matrix → matrix','Copy the current transformation matrix into the supplied array.');
entry('defaultmatrix','matrix → matrix','Read the device default transformation.');
entry('setmatrix','matrix → —','Replace the current transformation matrix.');
entry('initmatrix','— → —','Reset the transformation to the device default.');
entry('concat','matrix → —','Combine a transformation with the current matrix.');
entry('concatmatrix','first second result → result','Compose the two transforms into the third matrix.');
entry('invertmatrix','matrix result → result','Write the inverse into the destination matrix.');
entry('translate','dx dy → —','Move the user-space origin. Supply a matrix to return the translation instead.');
entry('rotate','degrees → —','Rotate the coordinate system. A matrix operand selects the matrix-returning form.');
entry('scale','sx sy → —','Rescale both axes. With a matrix operand, return the scale matrix.');
entry('transform','x y → x′ y′','Map a point using the current or a supplied matrix.');
entry('itransform','x y → x′ y′','Apply an inverse transform to a point.');
entry('dtransform idtransform','dx dy → dx′ dy′','Transform a displacement forward or backward, omitting translation.');
for (const [name, form, subject] of [
  ['gray','gray','gray level'],['rgbcolor','r g b','RGB components'],['hsbcolor','h s b','HSB components'],
  ['cmykcolor','c m y k','CMYK components'],['color','components…','color in the selected color space'],
  ['colorspace','space','color space'],['linewidth','width','stroke width'],
  ['linecap','style','line ending style'],['linejoin','style','line join style'],
  ['dash','lengths phase','dash pattern and phase'],['miterlimit','ratio','miter join limit'],
  ['flat','tolerance','curve approximation tolerance'],['smoothness','tolerance','shading smoothness tolerance'],
  ['overprint','flag','overprint setting'],['strokeadjust','flag','stroke adjustment setting'],
  ['overprintmode','mode','overprint mode'],['font','font','font'],['packing','flag','procedure packing preference'],
  ['objectformat','format','binary object format'],['halftone','halftone','halftone screen'],
  ['transfer','procedure','gray transfer function'],['colorrendering','dictionary','color rendering dictionary'],
  ['blackgeneration','procedure','black generation function'],['undercolorremoval','procedure','undercolor removal function']
]) {
  entry('set'+name,form+' → —','Select the '+subject+'.',
    name==='rgbcolor'?'ColorOperators checks color access and pops blue, green and red in that order.':undefined);
  entry('current'+name,'— → '+form,'Read the current '+subject+'.');
}
entry('initgraphics','— → —','Reset graphics parameters to their initial values.');
entry('showpage','— → —','Send the page for output and prepare a new page.',
  'Page output uses outputPage(false, depth).');
entry('copypage','— → —','Output the page and preserve graphics parameters. Strict Level 3 clears marks, Levels 1 and 2 retain them.',
  'Page output uses outputPage(true, depth).');
entry('erasepage','— → —','Erase page marks independently of the current clipping path.');
entry('setpagedevice','dictionary → —','Request page device settings such as the paper size.');
entry('currentpagedevice','— → dictionary','Retrieve page device parameters.');
entry('findfont','key → font','Look up a font. Check resource diagnostics for substitutions.');
entry('scalefont','font size → font','Return a font scaled uniformly.');
entry('makefont','font matrix → font','Apply a matrix to derive a new font.');
entry('selectfont','key size → —','Find, scale and select a font. A matrix can replace the size.');
entry('definefont','key font → font','Register a font for later lookup.');
entry('undefinefont','key → —','Remove a registered font.');
entry('show','string → —','Paint text in the current font and advance the current point.',
  'TextOperators checks for a current point before calling showText().');
entry('stringwidth','string → dx dy','Compute the text advance without painting.');
entry('glyphshow','name → —','Paint a named glyph from the current font.');
entry('charpath','string flag → —','Add glyph paths for the text to the current path.');
entry('image','imageDict → —','Paint sampled image data. Positional operands are another form.');
entry('imagemask','imageDict → —','Use one-bit image data to paint selected pixels with the current color.');
entry('colorimage','width height bits matrix source false n → —','Paint a color image from one interleaved data source.');
entry('execform','form → —','Execute a form in its graphics context.');
entry('makepattern','dictionary matrix → pattern','Build a pattern instance in the specified coordinate system.');
entry('setpattern','pattern → —','Use a colored pattern for subsequent marks.');
entry('defineresource','key object category → object','Register a resource under a category and key.');
entry('findresource','key category → object','Look up a resource by category and key.');
entry('resourcestatus','key category → status size true | false','Query the availability of a named resource.');
entry('undefineresource','key category → —','Remove a named resource.');
entry('languagelevel','— → integer','Read the reported language level. This binding is absent in the Level 1 profile.');
entry('file','name access → file','Open a file under the host access policy.');
entry('currentfile','— → file','Return the current source stream. Raw data may follow.');
entry('filter','source filterName → file','Wrap a stream in a filter. The selected filter may need parameters.');
entry('token','file → value true | false','Read a token without executing it. Reading from a string also returns the remainder.');
entry('read','file → byte true | false','Read one byte if available.');
entry('write','file byte → —','Write a byte to an open file.');
entry('readstring','file buffer → substring full','Read bytes into a string and indicate whether the buffer filled.');
entry('readline','file buffer → substring complete','Read up to a line ending or end of file.');
entry('writestring','file string → —','Write the bytes of a string.');
entry('closefile','file → —','Close the stream.');
entry('run','filename → …','Execute a program from a file if allowed by the host.');
entry('print','string → —','Send the bytes to the configured standard output.');
entry('= ==','object → —','Print an object and a newline. == uses a representation suitable for inspecting composites.');
entry('pstack stack','… → …','Print the operands from the top without removing them.');
entry('usertime','— → milliseconds','Read accumulated execution time.');
entry('realtime','— → milliseconds','Read the elapsed-time clock.');

entry('FontDirectory','— → dict','Inspect registered fonts visible in this allocation context.');
entry('GlobalFontDirectory SharedFontDirectory','— → dict','Access globally registered font definitions.');
entry('StandardEncoding ISOLatin1Encoding','— → array','Map character codes to glyph names using the named encoding vector.');
entry('findencoding','key → array','Look up a registered encoding by name.');
entry('rootfont','— → font','Access the root font when text traverses a composite font.');
entry('composefont','key CMap descendants → font','Construct a composite font from a character mapping and descendant fonts.');
entry('ashow','dx dy text → —','Add a constant displacement after each character.');
entry('widthshow','dx dy code text → —','Add spacing following occurrences of one character code.');
entry('awidthshow','cx cy code dx dy text → —','Combine per-character spacing with an extra offset for one code.');
entry('cshow','procedure text → …','Run a callback for each character with its code and advance.');
entry('kshow','procedure text → …','Invoke a procedure between successive characters for kerning.');
entry('xshow yshow xyshow','text displacements → —','Position successive glyphs using explicit horizontal, vertical or paired advances.');
entry('setcharwidth','wx wy → —','Specify the advance of a character being built.');
entry('setcachedevice','wx wy x₀ y₀ x₁ y₁ → —','Supply character advance and bounds for glyph caching.');
entry('setcachedevice2','wx wy x₀ y₀ x₁ y₁ vx vy ox oy → —','Include vertical metrics and an origin offset in the glyph cache request.');
entry('setcachelimit','bytes → —','Set the size limit for individual cached glyphs.');
entry('setcacheparams','mark parameters… → —','Set font cache parameters up to the nearest mark.');
entry('currentcacheparams','— → mark parameters…','Read the marked sequence of font cache parameters.');
entry('cachestatus','— → cache counters…','Report font cache usage and limits.');
entry('addglyph','metrics bitmap CID font → —','Install a bitmap and metrics for one character identifier.');
entry('removeglyphs','firstCID lastCID font → —','Drop a range of bitmap glyphs.');
entry('removeall','font → —','Clear all glyphs from the bitmap font.');
entry('StartData','format length → — | key length [masterName] → —','CIDInit reads CID data. FontSetInit reads a font set. Use the active procedure set to identify the format.');
entry('begincmap','— → —','Use the current dictionary to collect character mappings.');
entry('endcmap','— → —','Complete the active character mapping.');
entry('usecmap','name → —','Include mappings from a parent CMap.');
entry('usefont','index → —','Choose the descendant font for subsequent mappings.');
entry('beginrearrangedfont','name componentNames → —','Start building a font from a list of existing fonts.');
entry('endrearrangedfont','— → —','Finish the rearranged font definition.');
entry('beginusematrix','index → —','Select a CMap component for a placement transform.');
entry('endusematrix','matrix → —','Attach a placement matrix to the selected component.');
for (const [part,subject] of [
  ['bfchar','individual base font mappings'],['bfrange','base font ranges'],
  ['cidchar','individual character identifiers'],['cidrange','ranges of character identifiers'],
  ['codespacerange','permitted code ranges'],['notdefchar','fallback character mappings'],
  ['notdefrange','ranges of fallback mappings']
]) {
  entry('begin'+part,'count → —','Start a block of '+subject+'.');
  entry('end'+part,'entries… → —','Commit the declared block of '+subject+'.');
}
entry('GetHalftoneName','— → name','Query the screen name for color rendering selection.');
entry('GetPageDeviceName','— → name','Query the output device name for color rendering selection.');
entry('GetSubstituteCRD','intent → name','Choose a fallback color rendering dictionary for a rendering intent.');
entry('findcolorrendering','intent → key exact','Find the matching color rendering resource or choose a fallback.');
entry('setscreen','frequency angle spotProcedure → —','Set screen frequency, orientation and spot function.');
entry('currentscreen','— → frequency angle spotProcedure','Read the current halftone screen settings.');
entry('setcolorscreen','four screen triples → —','Assign separate halftone screens for color output.');
entry('currentcolorscreen','— → four screen triples','Read the screen settings of the four color components.');
entry('setcolortransfer','red green blue gray → —','Install four transfer procedures for component tone adjustment.');
entry('currentcolortransfer','— → red green blue gray','Read the four component transfer procedures.');
entry('settrapparams','dict → —','Set trapping parameters for subsequent zones.');
entry('currenttrapparams','— → dict','Read active trapping parameters.');
entry('settrapzone','— → —','Register the current path as a trapping zone and clear the path.');
entry('pathforall','move line curve close → …','Visit path segments using the matching callback procedure.');
entry('infill ineofill instroke','x y → boolean','Test a point against the current fill area, even-odd fill area or stroke.');
entry('inufill inueofill inustroke','x y userPath → boolean','Test a point against a user path with the selected fill or stroke rule.');
entry('setbbox','x₀ y₀ x₁ y₁ → —','Declare bounds for the path in user coordinates.');
entry('uappend','userPath → —','Append the supplied geometry to the current path.');
entry('upath','cache → userPath','Capture the current geometry as a user path.');
entry('ucache','— → —','Request caching inside a user path.');
entry('ufill ueofill','userPath → —','Fill a user path with the nonzero or even-odd rule.');
entry('ustroke','userPath → —','Stroke a supplied user path.');
entry('ustrokepath','userPath → —','Use the stroke outline of a user path as the current path.');
entry('ucachestatus','— → mark parameters…','Inspect the user path cache.');
entry('setucacheparams','mark parameters… → —','Set limits for cached user paths.');
entry('nulldevice','— → —','Select a device that discards marks.');
entry('resourceforall','template procedure scratch category → …','Visit resource keys that match a template in the selected category.');
entry('packedarray','objects… count → packedArray','Collect operands into a compact read-only array.');
entry('UserObjects','— → array','Read the user object table created on first definition.');
entry('defineuserobject','index object → —','Store an object under a numeric index.');
entry('execuserobject','index → …','Execute a previously stored user object.');
entry('undefineuserobject','index → —','Clear the indexed user object.');
entry('defineusername','index name → —','Associate a numeric index with a user name for binary input.');
entry('printobject','object tag → —','Write a tagged binary object to standard output.');
entry('writeobject','file object tag → —','Write a tagged binary object to a stream.');
entry('eexec','source → …','Execute encoded input, commonly used by Type 1 fonts.');
entry('bytesavailable','file → count','Report how many bytes the stream makes available.');
entry('fileposition','file → offset','Read the byte position of a seekable stream.');
entry('setfileposition','file offset → —','Move a seekable stream to the specified byte position.');
entry('status','file → boolean','Check whether a file object is open. The filename form queries file metadata.');
entry('filenameforall','pattern procedure scratch → …','Visit matching names exposed by the file policy.');
entry('readhexstring','file buffer → substring full','Decode hexadecimal byte pairs into a buffer.');
entry('writehexstring','file string → —','Send the bytes as hexadecimal pairs.');
entry('deletefile','filename → —','Remove a file if the host permits this operation.');
entry('renamefile','oldName newName → —','Change a file name subject to the host file policy.');
entry('resetfile','file → —','Discard buffered data on the file.');
entry('flushfile','file → —','Flush pending output or consume remaining input on a stream.');
entry('flush','— → —','Flush the standard output stream.');
entry('echo','boolean → —','Control echoing of interactive input.');
entry('prompt','— → —','Emit the interactive prompt.');
entry('executive start','— → …','Enter the interactive command loop.');
entry('startjob','persistent password → accepted','Request a job boundary. The standalone host declines the request.');
entry('quit','— → exit','Request termination of the current interpreter job.');
entry('setvmthreshold','bytes → —','Choose the threshold for VM reclamation.');
entry('vmreclaim','mode → —','Request VM reclamation or change its policy.');
entry('currentdevparams','device → dict','Read parameters of a named device.');
entry('setdevparams','device dict → —','Request parameter changes for a named device.');
entry('currentuserparams currentsystemparams','— → dict','Read user or system parameters.');
entry('setuserparams setsystemparams','dict → —','Update supported user or system parameters.');
entry('getuserparam getsystemparam','key → value','Read a specific user or system parameter.');
entry('statusdict','— → dict','Inspect host-specific status entries.');
entry('product version','— → string','Read the product identification or version string.');
entry('revision serialnumber','— → integer','Read the reported revision or serial identifier.');

export const gloss = name => help.get(name);
