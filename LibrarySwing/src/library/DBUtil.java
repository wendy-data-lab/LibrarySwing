package library;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBUtil {
    public static Connection getConn() {
        return getConn("library");
    }

    public static Connection getConn(String dbName) { // 支持连接指定数据库（数据库恢复时需连接 master 库）
        Connection conn = null;
        String url = "jdbc:sqlserver://localhost:1433;databaseName=" + dbName + ";encrypt=false;trustServerCertificate=true";
        String user = "sa";
        String pwd = "123456";
        try {
            Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver"); // 加载驱动
            conn = DriverManager.getConnection(url, user, pwd); // DriverManager 建立连接
        } catch (Exception e) {
            e.printStackTrace();
        }
        return conn;
    }

    public static void close(AutoCloseable... res) {// 统一关闭数据库资源
        for (AutoCloseable r : res) {
            if (r != null) {
                try {
                    r.close();
                } catch (Exception ignore) {
                }
            }
        }
    }

    public static String friendlyMessage(Throwable e) {
        String raw = e.getMessage() == null ? "" : e.getMessage().trim();
        int code = (e instanceof SQLException) ? ((SQLException) e).getErrorCode() : 0;
        if (code == 2627 || code == 2601) { // 主键、唯一约束重复
            return "【实体完整性冲突】主键或唯一值重复：编号/账号已存在，不能重复添加！"; // 实体完整性
        }
        if (code == 515) {
            return "【实体完整性冲突】必填字段不能为空，请填写完整后再提交！"; // NOT NULL 约束
        }
        if (code == 547) { // 外键约束或 CHECK 约束
            String up = raw.toUpperCase();
            if (up.contains("CHECK")) { // 含 CHECK 字样说明是用户定义完整性
                return "【用户定义完整性冲突】字段取值不符合 CHECK 约束（例如图书状态只能是“可借阅”或“已借出”）！"; // CHECK 约束
            }
            return "【参照完整性冲突】外键约束失败：引用的记录不存在，或该记录已被其他表引用，无法删除/修改！"; // 外键约束
        }
        if (code == 50000) { // 存储过程 RAISERROR 自定义提示
            return firstLine(raw); // 直接显示存储过程抛出的中文提示
        }
        if (code == 8152 || code == 2628) {
            return "【长度约束】输入内容过长，超出了字段长度限制！"; // varchar 长度限制
        }
        if (code == 241 || code == 242 || code == 245 || code == 8114 || code == 8115 || code == 8169) {
            return "【数据类型】输入的数据格式不正确，请输入合法的数字或日期！";
        }
        if (code == 2812) { // 找不到存储过程
            return "【存储过程】未找到对应的存储过程，请确认数据库脚本已完整执行！"; // 存储过程不存在
        }
        if (code == 208 || code == 207) { // 表/视图/列不存在
            return "【数据库对象】数据表/视图/字段不存在，请确认已执行数据库脚本！";
        }
        return "操作失败：" + firstLine(raw);
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return (i > 0 ? s.substring(0, i) : s).trim();
    }
}
