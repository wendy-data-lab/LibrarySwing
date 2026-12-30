package library;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;


public class BackupService {
    private static String esc(String path) { // SQL 字符串转义，路径里的单引号替换为两个单引号，防止SQL语法错误
        return path.replace("'", "''");
    }

    public static String backup(String path) { // 备份业务
        Connection conn = DBUtil.getConn(); // 获取数据库连接
        if (conn == null) return "数据库连接失败，请检查 SQL Server 服务是否已启动！";
        Statement st = null; // Statement用来执行静态SQL语句
        try {
            st = conn.createStatement();
            st.execute("BACKUP DATABASE library TO DISK = '" + esc(path) + "' WITH INIT"); // 执行备份，WITH INIT 覆盖旧备份文件
            return null; // 返回null代表备份成功
        } catch (SQLException e) { // 捕获数据库操作异常
            return "备份失败：" + DBUtil.friendlyMessage(e);
        } finally {
            DBUtil.close(st, conn); // 释放数据库资源，避免连接泄漏
        }
    }

    public static String restore(String path) { // 恢复业务
        Connection conn = DBUtil.getConn("master"); // 恢复数据库必须连接master系统数据库
        if (conn == null) return "数据库连接失败，请检查 SQL Server 服务是否已启动！";
        Statement st = null;
        try {
            st = conn.createStatement();
            st.execute("ALTER DATABASE library SET SINGLE_USER WITH ROLLBACK IMMEDIATE"); // 单用户模式，立刻断开其他占用连接，防止恢复被占用
            try {
                st.execute("RESTORE DATABASE library FROM DISK = '" + esc(path) + "' WITH REPLACE"); // WITH REPLACE 强制覆盖现有库
            } finally {
                try {
                    st.execute("ALTER DATABASE library SET MULTI_USER"); // 无论恢复成败都切回多用户，允许其他客户端访问
                } catch (SQLException ignore) {
                }
            }
            return null; // 返回null代表恢复成功
        } catch (SQLException e) { // 捕获数据库操作异常
            return "恢复失败：" + DBUtil.friendlyMessage(e);
        } finally {
            DBUtil.close(st, conn); // 释放数据库资源
        }
    }
}
