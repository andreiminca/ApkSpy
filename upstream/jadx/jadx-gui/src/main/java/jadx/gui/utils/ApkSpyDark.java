package jadx.gui.utils;

import com.formdev.flatlaf.FlatDarkLaf;
import javax.swing.UIDefaults;
import javax.swing.plaf.ColorUIResource;

public final class ApkSpyDark extends FlatDarkLaf {
    public static final String NAME="ApkSpy Dark";
    @Override public String getName(){return NAME;}
    private static void color(UIDefaults defaults,int rgb,String keys){
        var value=new ColorUIResource(rgb);
        for(String key:keys.split(" "))defaults.put(key,value);
    }
    @Override public UIDefaults getDefaults(){
        UIDefaults d=super.getDefaults();
        color(d,0x1d2129,"Panel.background Viewport.background ScrollPane.background Tree.background Table.background List.background SplitPane.background TabbedPane.background Control.background");
        color(d,0x242a34,"TitlePane.background TitlePane.inactiveBackground MenuBar.background ToolBar.background PopupMenu.background MenuItem.background Menu.background");
        color(d,0x151920,"TextArea.background EditorPane.background TextField.background TextPane.background");
        color(d,0xd7e2ee,"Label.foreground Tree.foreground MenuBar.foreground Menu.foreground MenuItem.foreground TextField.foreground Panel.foreground TitlePane.foreground");
        color(d,0x363e4e,"Separator.foreground ToolBar.separatorColor Component.borderColor MenuBar.borderColor");
        color(d,0x17496c,"TextArea.selectionBackground Tree.selectionBackground List.selectionBackground Table.selectionBackground EditorPane.selectionBackground MenuItem.selectionBackground");
        color(d,0x45dafa,"Component.accentColor Component.focusColor Component.focusedBorderColor ProgressBar.foreground EditorPane.caretForeground");
        color(d,0x282e39,"TabbedPane.selectedBackground Tree.selectionInactiveBackground");
        color(d,0x222730,"TabbedPane.hoverColor TabbedPane.focusColor");
        color(d,0x363e4e,"TabbedPane.underlineColor TabbedPane.inactiveUnderlineColor");
        d.put("Component.arc",5);
        d.put("Button.arc",5);
        d.put("TextComponent.arc",4);
        d.put("TabbedPane.tabHeight",29);
        d.put("TabbedPane.tabSelectionHeight",0);
        return d;
    }
}
