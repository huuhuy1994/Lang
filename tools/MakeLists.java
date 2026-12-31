import com.huuhuy.lang.core.FilterList;
import java.io.*;
/** Biên dịch danh sách chặn dạng chữ thành tệp nhúng trong APK. */
public class MakeLists {
    public static void main(String[] a) throws Exception {
        for (int i = 0; i + 1 < a.length; i += 2) {
            try (InputStream in = new FileInputStream(a[i]); OutputStream out = new BufferedOutputStream(new FileOutputStream(a[i + 1]))) {
                FilterList f = FilterList.parse(in);
                f.write(out);
                System.out.println(a[i + 1] + ": " + f.block.size() + " miền");
            }
        }
    }
}
