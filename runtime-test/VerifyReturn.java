import java.io.File;
import java.util.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;

class VerifyReturn {
    static Map<String,Integer> inspect(String file) throws Exception {
        var container=DexFileFactory.loadDexContainer(new File(file),Opcodes.getDefault());
        var dex=container.getEntry("classes2.dex").getDexFile();
        var cls=dex.getClasses().stream().filter(c->c.getType().equals("La2/a;")).findFirst().orElseThrow();
        Map<String,Integer> values=new TreeMap<>();
        for(Method m:cls.getMethods()){
            if(m.getName().equals("<init>"))throw new AssertionError("Unexpected constructor in APK");
            if(!List.of("A","B").contains(m.getName()) || !m.getParameterTypes().isEmpty() || !m.getReturnType().equals("I"))continue;
            var insns=m.getImplementation().getInstructions().iterator();
            var load=insns.next();
            var ret=insns.next();
            if(load.getOpcode()!=Opcode.CONST_4 || ret.getOpcode()!=Opcode.RETURN || insns.hasNext() ||
                    ((OneRegisterInstruction)load).getRegisterA()!=((OneRegisterInstruction)ret).getRegisterA())
                throw new AssertionError(m);
            values.put(m.getName(),((NarrowLiteralInstruction)load).getNarrowLiteral());
        }
        System.out.println(file+" classes2.dex La2/a; "+values+" no instance constructor");
        return values;
    }
    public static void main(String[] args) throws Exception {
        if(!inspect(args[0]).equals(Map.of("A",1,"B",2)))throw new AssertionError("Unexpected input");
        for(int i=1;i<args.length;i++)
            if(!inspect(args[i]).equals(Map.of("A",2,"B",2)))throw new AssertionError("Bad patch");
    }
}
