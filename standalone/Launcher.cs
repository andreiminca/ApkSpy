using System;
using System.IO;
using System.Diagnostics;
using System.Windows.Forms;
using System.Reflection;
[assembly: AssemblyTitle("ApkSpy")]
[assembly: AssemblyDescription("ApkSpy — Android Reverse Engineering IDE")]
[assembly: AssemblyCompany("ApkSpy")]
[assembly: AssemblyProduct("ApkSpy")]
[assembly: AssemblyVersion("1.2.0.0")]
[assembly: AssemblyFileVersion("1.2.0.0")]

static class Launcher {
    [STAThread]
    static void Main(string[] args) {
        try {
            var root=AppDomain.CurrentDomain.BaseDirectory;
            var home=Path.Combine(root,"runtime");
            var user=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"ApkSpy");
            var start=new ProcessStartInfo(Path.Combine(home,"bin","javaw.exe"));
            start.WorkingDirectory=root;
            start.UseShellExecute=false;
            start.EnvironmentVariables["JAVA_HOME"]=home;
            start.EnvironmentVariables["JADX_CONFIG_DIR"]=Path.Combine(user,"config");
            start.EnvironmentVariables["JADX_CACHE_DIR"]=Path.Combine(user,"cache");
            start.Arguments="-Xms128M -XX:MaxRAMPercentage=70 --add-opens=java.base/java.lang=ALL-UNNAMED --enable-native-access=ALL-UNNAMED -Dsun.java2d.d3d=false -Dsun.java2d.noddraw=true -cp \"lib/*\" jadx.gui.JadxGUI";
            foreach (string file in args) start.Arguments+=" \""+Path.GetFullPath(file).Replace("\"","")+"\"";
            Process.Start(start);
        } catch (Exception e) {
            MessageBox.Show(e.Message+"\nExtract the complete ApkSpy folder before launching.","ApkSpy",MessageBoxButtons.OK,MessageBoxIcon.Error);
        }
    }
}
