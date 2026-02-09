package excel;

import java.io.ByteArrayInputStream;
import java.util.List;

import org.apache.commons.text.StringEscapeUtils;

import com.aspose.words.Document;
import com.aspose.words.License;
import com.aspose.words.SaveFormat;
import com.creatsoft.sun.common.codec.EncodeUtils;

import cn.hutool.db.Db;
import cn.hutool.db.Entity;

public class AsposeExportDemo {
    public static void main(String[] args) throws Exception {
        String sql = ("select a.*,p.name as department,b.flowid,b.approvestate,b.userid,u.realName,"
            + "    c.formwidth,c.formheight from vs_water_cooler_report a"
            + "    left join flow_business_subject b ON a.subjectid = b.id"
            + "    left join sys_user u ON b.userid = u.id AND u.delflag = '0'"
            + "    left join flow_entry c ON b.entryid = c.id left join sys_organization p on a.orgid = p.id"
            + "    and p.delflag = '0'  where  a.delflag = '0'   and a.id = '1850109087078907906'");

        String sql1 = "select * from corr_anticorrosioncomment where id='395217340'";
        List<Entity> result = Db.use().query(sql1);
        Entity entity = result.get(0);

        String title = new String(entity.getStr("FIRSTPAGECOMMENT"));
        String content = new String(EncodeUtils.decodeHex(entity.getStr("CRUDEOILCOMMENT")));
        String summary = new String(EncodeUtils.decodeHex(entity.getStr("FLUEGASCOMMENT")));
        // 转换可识别标签信息
        String contentHtml = "<html><span style='font-family: simsun;'>"
            + StringEscapeUtils.unescapeHtml4(title + content + summary) + "</span></html>";

        System.out.println(contentHtml);
        exportWord(contentHtml);
    }

    private static void exportWord(String html) throws Exception {

        License license = new License();
        license.setLicense("");
        // 1. 从 HTML 字符串创建文档
        Document doc = new Document(new ByteArrayInputStream((html).getBytes()));

        // 2. 导出为 Word 文档（DOCX）
        doc.save("f:/output.docx", SaveFormat.DOCX);

        // 3. 直接导出为 PDF
        doc.save("f:/output.pdf", SaveFormat.PDF);
    }
}
