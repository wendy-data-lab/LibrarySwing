package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;


public class MyBorrowPanel extends JPanel implements Reloadable {// 读者：个人借阅记录查询与归还
    private String acc;
    private JTextField txtStart, txtEnd, txtName;
    private JTable table;
    private DefaultTableModel tableModel;
    private JButton btnQuery, btnReset;

    public MyBorrowPanel(String acc) {
        this.acc = acc; // 保存当前登录读者账号，用来筛选本人借阅记录
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("借阅开始日期："));
        txtStart = new JTextField(8);
        row1.add(txtStart);
        row1.add(new JLabel("结束日期："));
        txtEnd = new JTextField(8);
        row1.add(txtEnd);
        row1.add(new JLabel("书名："));
        txtName = new JTextField(10);
        row1.add(txtName);
        btnQuery = new JButton("查询");
        btnReset = new JButton("重置");
        row1.add(btnQuery);
        row1.add(btnReset);
        top.add(row1);
        JLabel tip = new JLabel("提示：日期格式 yyyy-MM-dd");
        tip.setForeground(Color.GRAY);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(tip);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        tableModel = UiUtil.readOnlyModel("图书编号", "书名", "借阅时间", "归还时间", "罚款(元)", "状态");
        table = UiUtil.readOnlyTable(tableModel);
        add(new JScrollPane(table), BorderLayout.CENTER); // 表格放入滚动面板，数据多可以滚动

        btnQuery.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                loadData();
            }
        });
        btnReset.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                txtStart.setText("");
                txtEnd.setText("");
                txtName.setText("");
                loadData(); // 清空条件后重新加载全部记录
            }
        });

        loadData(); // 面板初始化时加载一次借阅数据
    }

    public void reload() {
        loadData(); // 实现刷新接口，切换标签页自动调用
    }

    private Timestamp parseDate(String s, boolean end) {// 日期解析方法，把字符串转为时间戳，end标记用于处理结束日期边界
        if (s == null || s.trim().equals("")) return null;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        f.setLenient(false); // 关闭宽松校验，非法日期直接抛出异常
        try {
            Date d = f.parse(s.trim());
            return new Timestamp(d.getTime() + (end ? 86400000L : 0));
        } catch (ParseException e) {
            return null;
        }
    }

    private void loadData() {
        String sStart = txtStart.getText().trim();
        String sEnd = txtEnd.getText().trim();
        String name = txtName.getText().trim();
        Timestamp tStart = null, tEnd = null;// 解析起始日期，校验格式
        if (!sStart.equals("")) {
            tStart = parseDate(sStart, false);
            if (tStart == null) {
                UiUtil.error(this, "开始日期格式不正确，应为 yyyy-MM-dd");
                return;
            }
        }// 解析结束日期，向后加一天，实现区间包含当天
        if (!sEnd.equals("")) {
            tEnd = parseDate(sEnd, false);
            if (tEnd == null) {
                UiUtil.error(this, "结束日期格式不正确，应为 yyyy-MM-dd");
                return;
            }
            tEnd = new Timestamp(tEnd.getTime() + 86400000L);
        }// 时间范围合法性校验
        if (tStart != null && tEnd != null && tStart.after(tEnd)) {
            UiUtil.error(this, "开始日期不能晚于结束日期");
            return;
        }

        StringBuilder sql = new StringBuilder(
                "select bw.bid, bk.bname, bw.borrowtime, bw.returntime, bw.fine, rt.days as limitdays "
                + "from borrow bw left join book bk on bw.bid = bk.bid " // 左连接：图书被删除后借阅记录仍保留
                + "left join reader r on bw.acc = r.acc left join rtype rt on r.tid = rt.tid "
                + "where bw.acc = ?");
        List<Object> params = new ArrayList<Object>();
        params.add(acc); // 固定条件：只查询当前读者自己的借阅记录
        if (tStart != null) {
            sql.append(" and bw.borrowtime >= ?");
            params.add(tStart);
        }
        if (tEnd != null) {
            sql.append(" and bw.borrowtime < ?");
            params.add(tEnd);
        }
        if (!name.equals("")) {
            sql.append(" and bk.bname like ?"); // 书名模糊查询
            params.add("%" + name + "%");
        }
        sql.append(" order by bw.borrowtime desc, bw.bid"); // 按借阅时间倒序，新借阅排在前面

        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            tableModel.setRowCount(0); // 清空旧表格数据
            pst = conn.prepareStatement(sql.toString());
            for (int i = 0; i < params.size(); i++) {
                pst.setObject(i + 1, params.get(i)); // 依次给占位符赋值
            }
            rs = pst.executeQuery(); // 执行查询得到结果集
            while (rs.next()) {
                Timestamp borrowtime = rs.getTimestamp("borrowtime");
                Timestamp returntime = rs.getTimestamp("returntime");
                String state;
                if (returntime != null) {
                    state = "已归还"; // 归还时间不为空，代表已经还书
                } else {
                    // 取出该读者类型允许借阅天数，默认30天
                    int days = rs.getObject("limitdays") == null ? 30 : rs.getInt("limitdays");
                    long due = borrowtime.getTime() + days * 86400000L;
                    state = System.currentTimeMillis() > due ? "已逾期" : "借阅中"; // 和当前时间对比判断逾期
                }
                String bname = rs.getString("bname"); // 图书已删除时左连接该列为 null
                tableModel.addRow(new Object[]{
                        rs.getInt("bid"),
                        bname == null ? "（图书已删除）" : bname,
                        UiUtil.fmtTs(borrowtime),
                        UiUtil.fmtTs(returntime),
                        UiUtil.fmtMoney(rs.getBigDecimal("fine")),
                        state
                });
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 释放数据库资源
        }
    }
}
