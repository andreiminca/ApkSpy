package dev.apkjadx.probe;
import android.app.*;
import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;

public final class Probe extends Instrumentation {
    public void onCreate(Bundle b) { super.onCreate(b); start(); }
    public void onStart() {
        Bundle report=new Bundle();
        runOnMainSync(()->{
            try {
                Context ctx=getTargetContext();
                String pkg=ctx.getPackageName();
                int layout=ctx.getResources().getIdentifier("search_book_contents_list_item","layout",pkg);
                View row=LayoutInflater.from(ctx).inflate(layout,null);
                TextView page=row.findViewById(ctx.getResources().getIdentifier("page_number_view","id",pkg));
                TextView snippet=row.findViewById(ctx.getResources().getIdentifier("snippet_view","id",pkg));
                Class<?> result=ctx.getClassLoader().loadClass(pkg+".book.SearchBookContentsResult");
                Constructor<?> ctor=result.getDeclaredConstructor(String.class,String.class,String.class,boolean.class);
                ctor.setAccessible(true);
                Method set=row.getClass().getMethod("set",result);
                String longText=new String(new char[80]).replace('\0','X');
                String[][] cases={{"  A\nB\tC\u007f!  ","ABC!"},{longText+"more",longText},{" \n  ",""}};
                for(int i=0;i<cases.length;i++){
                    String number="Page "+(i+1);
                    set.invoke(row,ctor.newInstance("id",number,cases[i][0],true));
                    String actual=number.equals(page.getText().toString()) ? snippet.getText().toString() : "PAGE_MISMATCH";
                    String desc=String.valueOf(snippet.getContentDescription());
                    if(!actual.equals(cases[i][1]) || !desc.equals(pkg+": "+cases[i][1]))
                        throw new AssertionError(actual+" / "+desc);
                    report.putString("case"+i,"PASS "+page.getText()+" length="+actual.length()+" description="+desc);
                }
                report.putString("row",row.getClass().getName());
            } catch(Throwable t){report.putString("error",android.util.Log.getStackTraceString(t));}
        });
        finish(report.containsKey("error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,report);
    }
}
