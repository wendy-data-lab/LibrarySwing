package library;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

public class BorrowService {
    public static final BigDecimal FINE_PER_DAY = new BigDecimal("0.20"); // 逾期罚款标准：0.20 元/天

    // 借书：Java 只校验业务规则（禁用、读者类型、最大借阅量）；读者/图书是否存在、是否已借出、是否重复借阅均由存储过程 spborrow 校验并写入 borrow，图书状态由触发器 trgborrow 维护
    public static String borrow(String acc, int bid) {
        Connection conn = DBUtil.getConn();
        if (conn == null) return "数据库连接失败，请检查 SQL Server 服务是否已启动！";
        PreparedStatement pst = null;
        ResultSet rs = null;
        CallableStatement cs = null; // 用于调用存储过程的对象
        try {
            pst = conn.prepareStatement(
                    "select coalesce(nullif(r.status,''),'正常') as status, r.tid, rt.tname, rt.maxnum "
                    + "from reader r left join rtype rt on r.tid = rt.tid where r.acc = ?");
            pst.setString(1, acc); // 绑定读者账号,按账号查当前读者资格
            rs = pst.executeQuery();
            if (rs.next()) { // 读者存在时才做 Java 侧业务规则校验；读者不存在时交给 spborrow 报“读者不存在!”
                String status = rs.getString("status");
                if ("禁用".equals(status) || "禁止借书".equals(status)) { // 禁用账号禁止借书
                    return "借书失败：该读者账号已被禁用，禁止借书！";
                }
                if (rs.getObject("tid") == null) { // 读者类型被删除后外键置空
                    return "借书失败：该读者未分配读者类型，请联系管理员！";
                }
                int maxnum = rs.getInt("maxnum");
                String tname = rs.getString("tname");
                rs.close();
                pst.close();

                pst = conn.prepareStatement("select count(*) from borrow where acc = ? and returntime is null"); // 统计该读者未归还图书数量
                pst.setString(1, acc);//按账号统计未还本数
                rs = pst.executeQuery();
                rs.next();
                int cur = rs.getInt(1);
                rs.close();
                pst.close();
                if (cur >= maxnum) { // 判断是否达到该读者类型最大借阅上限
                    return "借书失败：当前已借 " + cur + " 本，已达到【" + tname + "】最大借阅数量（" + maxnum + " 本），请先归还部分图书！";
                }
            }

            cs = conn.prepareCall("{call spborrow(?,?)}"); // 调用借书存储过程：由数据库校验读者/图书/状态/重复借阅并插入 borrow
            cs.setString(1, acc);//调 spborrow(@acc, @bid)
            cs.setInt(2, bid);
            cs.execute(); // 执行存储过程，触发器 trgborrow 自动把图书状态改为“已借出”
            return null;
        } catch (SQLException e) {
            return "借书失败：" + DBUtil.friendlyMessage(e); // 存储过程 RAISERROR(50000) 的中文提示由此返回
        } finally {
            DBUtil.close(rs, pst, cs, conn); // 统一关闭全部数据库资源
        }
    }

    // 还书：是否存在未还记录、更新 returntime 全部由存储过程 spreturn 完成，图书状态由触发器 trgreturn 恢复；Java 只做逾期罚款计算
    public static String returnBook(String acc, int bid) {
        Connection conn = DBUtil.getConn();
        if (conn == null) return "数据库连接失败，请检查 SQL Server 服务是否已启动！";
        PreparedStatement pst = null;
        ResultSet rs = null;
        CallableStatement cs = null; // 用于调用存储过程的对象
        PreparedStatement up = null;
        try {
            cs = conn.prepareCall("{call spreturn(?,?)}"); // 调用还书存储过程：没有未还记录时由 RAISERROR 报错
            cs.setString(1, acc);//调 spreturn(@acc, @bid)
            cs.setInt(2, bid);
            cs.execute(); // 执行存储过程，触发器 trgreturn 将图书状态恢复为“可借阅”
            cs.close();
            cs = null;

            // borrow 主键为(bid,acc,borrowtime)，同一读者同一本书可有多条历史记录：按归还时间倒序取本次刚归还的记录算罚款
            pst = conn.prepareStatement(
                    "select top 1 bw.borrowtime, rt.days from borrow bw "
                    + "join reader r on bw.acc = r.acc left join rtype rt on r.tid = rt.tid "
                    + "where bw.acc = ? and bw.bid = ? and bw.returntime is not null "
                    + "order by bw.returntime desc");
            pst.setString(1, acc);//查最新一条已归还记录算罚款
            pst.setInt(2, bid);
            rs = pst.executeQuery();
            if (rs.next()) {
                Timestamp borrowTime = rs.getTimestamp("borrowtime"); // 获取本次借阅时间（同时是复合主键的一部分，用于定位记录）
                int days = rs.getObject("days") == null ? 30 : rs.getInt("days"); // 读取允许借阅天数，为空默认30天
                rs.close();
                pst.close();

                long dueMillis = borrowTime.getTime() + days * 86400000L; // 计算应还时间的时间戳
                long diff = System.currentTimeMillis() - dueMillis;
                if (diff > 0) { // 当前时间超过应还时间，判定逾期
                    int overdueDays = (int) Math.ceil(diff / 86400000.0); // 向上取整得到逾期天数
                    BigDecimal fine = FINE_PER_DAY.multiply(new BigDecimal(overdueDays)).setScale(2, RoundingMode.HALF_UP); // 计算罚款，保留两位小数
                    // setTimestamp 的毫秒精度与 SQL Server datetime 的 1/300 秒刻度不完全一致，直接等值比较会匹配到 0 行，故转字符串再由数据库 CONVERT 回 datetime
                    String bt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(borrowTime);
                    up = conn.prepareStatement("update borrow set fine = ? where bid = ? and acc = ? and borrowtime = CONVERT(datetime, ?, 121)"); // 按复合主键只更新本次归还记录
                    up.setBigDecimal(1, fine);
                    up.setInt(2, bid);
                    up.setString(3, acc);
                    up.setString(4, bt);
                    up.executeUpdate(); // 将罚款金额更新到借阅记录
                    return "还书成功！图书状态已恢复为“可借阅”。\n逾期 " + overdueDays + " 天，应缴罚款 " + fine.toPlainString() + " 元。";
                }
            }
            return "还书成功！图书状态已恢复为“可借阅”。";
        } catch (SQLException e) {
            return "还书失败：" + DBUtil.friendlyMessage(e); // 存储过程 RAISERROR 的提示由此返回
        } finally {
            DBUtil.close(rs, pst, up, cs, conn); // 统一释放数据库资源
        }
    }
}
