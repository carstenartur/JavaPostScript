// SPDX-License-Identifier: MIT
path = getArgument();
if (path=="") path = File.openDialog("Select ruler.eps");
run("Trusted PostScript or EPS...", "open=["+path+"] resolution=144 page=1");
if (getWidth()!=288 || getHeight()!=144) exit("Expected 288 x 144 pixels");
black = 0;
for (x=0; x<144; x++) {
    if ((getPixel(x,72) & 0xffffff)==0) black++;
}
getPixelSize(unit, pw, ph);
if (black!=72 || abs(pw-1/144)>0.000001) exit("Unexpected width or scale");
print(black+" px  "+d2s(black*pw*25.4,2)+" mm");
return "EPS measurement passed";
