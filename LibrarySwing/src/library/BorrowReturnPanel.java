package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;
import java.text.SimpleDateFormat;

// 读者：借还书管理
public class BorrowReturnPanel extends JPanel implements Reloadable { // 实现刷新接口
    private String acc;
    private JTextField txtKey; // 按书名模糊查询输入框
    private JTable tBorrowable, tMy;
    private DefaultTableModel mBorrowable, mMy;
    private JButton btnQuery, btnBorrow, btnReturn;

    public BorrowReturnPanel(String acc) {
        this.acc = acc;
        setLayout(new GridLayout(2, 1, 8, 8));
        UiUtil.pad(this, 8, 8, 8, 8);

        // 借书
        JPanel pBorrow = new JPanel(new BorderLayout(0, 4));
        pBorrow.setBorder(BorderFactory.createTitledBorder("借书（选择馆藏中状态为“可借阅”的图书）"));
        JPanel bTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bTop.add(new JLabel("书名模糊："));
        txtKey = new JTextField(14);
        bTop.add(txtKey);
        btnQuery = new JButton("查询可借图书");
        bTop.add(btnQuery);
        JLabel bTip = new JLabel("借阅规则：受读者类型最大借阅数量限制；账号被禁用或图书已被借出时不能借书。");
        bTip.setForeground(Color.GRAY);
        bTop.add(bTip);
        pBorrow.add(bTop, BorderLayout.NORTH);

        mBorrowable = UiUtil.readOnlyModel("图书编号", "书名", "作者", "出版社", "分类", "状态");
        tBorrowable = UiUtil.readOnlyTable(mBorrowable);
        pBorrow.add(new JScrollPane(tBorrowable), BorderLayout.CENTER);

        JPanel bBottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnBorrow = new JButton("借阅选中图书");
        bBottom.add(btnBorrow);
        pBorrow.add(bBottom, BorderLayout.SOUTH);
        add(pBorrow);

        //还书
        JPanel pReturn = new JPanel(new BorderLayout(0, 4));
        pReturn.setBorder(BorderFactory.createTitledBorder("还书（选择本人在借且尚未归还的图书）"));
        JLabel rTip = new JLabel("以下为当前账号尚未归还的借阅记录,逾期按 0.20 元/天计算罚款。");
        rTip.setForeground(Color.GRAY);
        JPanel rTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        rTop.add(rTip);
        pReturn.add(rTop, BorderLayout.NORTH);

        mMy = UiUtil.readOnlyModel("图书编号", "书名", "借阅时间", "应还日期", "状态");
        tMy = UiUtil.readOnlyTable(mMy);
        pReturn.add(new JScrollPane(tMy), BorderLayout.CENTER);

        JPanel rBottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnReturn = new JButton("归还选中图书");
        rBottom.add(btnReturn);
        pReturn.add(rBottom, BorderLayout.SOUTH);
        add(pReturn);

        btnQuery.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { loadBorrowable(); }
        });
        btnBorrow.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doBorrow(); }
        });
        btnReturn.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doReturn(); }
        });

        reload();
    }

    public void reload() {
        loadBorrowable();
        loadMy(); // 同时刷新可借图书和个人借阅记录
    }

    private void loadBorrowable() {// 可借阅图书列表（基于视图 vbook）
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            mBorrowable.setRowCount(0); // 清空旧数据
            String kw = txtKey.getText().trim();
            String sql = "select bid,bname,author,press,cname,status from vbook where status='可借阅'"; // 基于视图查可借图书
            if (!kw.equals("")) sql += " and bname like ?";
            sql += " order by bid";
            pst = conn.prepareStatement(sql); // 预编译防止注入
            if (!kw.equals("")) pst.setString(1, "%" + kw + "%"); // 模糊查询通配符
            rs = pst.executeQuery(); // 执行查询
            while (rs.next()) {
                mBorrowable.addRow(new Object[]{rs.getInt("bid"), rs.getString("bname"), rs.getString("author"),
                        rs.getString("press"), rs.getString("cname"), rs.getString("status")});
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 释放数据库资源
        }
    }

    private void loadMy() {
        Connection conn = DBUtil.getConn();
        if (conn == null) return;
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            mMy.setRowCount(0);
            pst = conn.prepareStatement( // 多表连接：借阅表、图书表、读者表、读者类型表
                    "select bw.bid, bk.bname, bw.borrowtime, rt.days as limitdays from borrow bw "
                    + "left join book bk on bw.bid = bk.bid left join reader r on bw.acc = r.acc " // 左连接：图书删除后在借记录仍可显示与归还
                    + "left join rtype rt on r.tid = rt.tid where bw.acc = ? and bw.returntime is null "
                    + "order by bw.borrowtime, bw.bid");
            pst.setString(1, acc); // 绑定当前登录账号
            rs = pst.executeQuery();
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
            while (rs.next()) {
                Timestamp bt = rs.getTimestamp("borrowtime");
                int days = rs.getObject("limitdays") == null ? 30 : rs.getInt("limitdays");
                long due = bt.getTime() + days * 86400000L; // 应还时间 = 借阅时间 + 允许借阅天数
                String state = System.currentTimeMillis() > due ? "已逾期" : "借阅中"; // 时间对比判断逾期
                String bname = rs.getString("bname"); // 图书已删除时左连接该列为 null
                mMy.addRow(new Object[]{rs.getInt("bid"), bname == null ? "（图书已删除）" : bname,
                        fmt.format(bt), fmt.format(new java.util.Date(due)), state});
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询在借图书失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn);
        }
    }

    private void doBorrow() {// 借书：调用 BorrowService（内部调用存储过程 spborrow，触发器 trgborrow 修改图书状态）
        int row = tBorrowable.getSelectedRow();//引入row
        if (row < 0) { UiUtil.info(this, "请先选中要借阅的图书"); return; }
        int bid = Integer.parseInt(mBorrowable.getValueAt(row, 0).toString());
        String bname = String.valueOf(mBorrowable.getValueAt(row, 1));
        if (!UiUtil.confirm(this, "确认借阅《" + bname + "》（编号 " + bid + "）？")) return;
        String msg = BorrowService.borrow(acc, bid); // 调用借书业务（存储过程 + 业务规则校验）
        if (msg == null) {
            UiUtil.info(this, "借书成功！\n图书：《" + bname + "》（编号 " + bid + "）\n借阅人：" + acc);
        } else {
            UiUtil.error(this, msg);
        }
        reload();
    }

    private void doReturn() { // 还书：调用 BorrowService（内部调用存储过程 spreturn，触发器 trgreturn 恢复图书状态）
        int row = tMy.getSelectedRow();
        if (row < 0) { UiUtil.info(this, "请先选中要归还的图书"); return; }
        int bid = Integer.parseInt(mMy.getValueAt(row, 0).toString());
        String bname = String.valueOf(mMy.getValueAt(row, 1));
        if (!UiUtil.confirm(this, "确认归还《" + bname + "》（编号 " + bid + "）？\n若已逾期将自动计算罚款。")) return;
        String msg = BorrowService.returnBook(acc, bid); // 调用还书业务（存储过程 + 逾期罚款）
        if (msg != null && msg.startsWith("还书成功")) {
            UiUtil.info(this, msg);
        } else {
            UiUtil.error(this, msg == null ? "还书失败" : msg);
        }
        reload();
    }
}
