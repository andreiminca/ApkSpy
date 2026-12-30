import com.formdev.flatlaf.extras.FlatSVGIcon;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

class Icons {
    public static void main(String[] args) throws Exception {
        Path dir=Path.of(args[0]);
        var logo=new FlatSVGIcon(dir.resolve("apkspy.svg").toFile());
        int[] sizes={16,24,32,48,64,128,256};
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        var header=ByteBuffer.allocate(6+16*sizes.length).order(ByteOrder.LITTLE_ENDIAN);
        header.putShort((short)0).putShort((short)1).putShort((short)sizes.length);
        for(int size:sizes){
            var image=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
            var g=image.createGraphics();
            logo.derive(size,size).paintIcon(null,g,0,0);
            g.dispose();
            var png=new ByteArrayOutputStream();
            ImageIO.write(image,"png",png);
            Files.write(dir.resolve("apkspy-"+size+".png"),png.toByteArray());
            header.put((byte)size).put((byte)size).putShort((short)0).putShort((short)1).putShort((short)32)
                .putInt(png.size()).putInt(header.capacity()+data.size());
            png.writeTo(data);
        }
        try(var out=Files.newOutputStream(Path.of("standalone/ApkSpy.ico"))){
            out.write(header.array());data.writeTo(out);
        }
        var mark=new BufferedImage(690,180,BufferedImage.TYPE_INT_ARGB);
        var g=mark.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x161b23));g.fillRoundRect(0,0,690,180,34,34);
        logo.derive(128,128).paintIcon(null,g,35,26);
        g.setFont(new Font("Segoe UI",Font.BOLD,126));
        g.setColor(Color.WHITE);g.drawString("Apk",191,131);
        g.setColor(new Color(0x48dffa));g.drawString("Spy",191+g.getFontMetrics().stringWidth("Apk"),131);
        g.dispose();
        ImageIO.write(mark,"png",new File("standalone/ApkSpy.png"));
    }
}
