package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class BookPanel extends JPanel implements Reloadable { // 实现刷新接口
    private int role;
    private String acc;
    private String uname;

    private JTable table;
    private BookTableModel tableModel;
    private JTextField searchText;
    private JComboBox<String> cbKind;
    private JComboBox<String> cbStatus;
    private JButton btnQuery, btnAdd, btnEdit, btnDel;
    private JButton btnBorrow, btnReturn;

    public BookPanel(int role, String acc, String uname) {
        this.role = role;
        this.acc = acc;
        this.uname = uname;
        setLayout(new BorderLayout());

        
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        searchText = new JTextField(12);
        btnQuery = new JButton("查询");
        if (role == 1) { // role=1管理员，拥有更多筛选条件
            row1.add(new JLabel("查询字段："));
            cbKind = new JComboBox<String>(new String[]{"全部字段(书名/出版社/分类)", "按书名", "按出版社", "按图书类别"});
            row1.add(new JLabel("关键字："));
            row1.add(searchText);
            row1.add(new JLabel("状态："));
            cbStatus = new JComboBox<String>(new String[]{"全部状态", "可借阅", "已借出"});
            row1.add(cbStatus);
            row1.add(btnQuery);
        } else { // 普通读者权限
            row1.add(new JLabel("查询方式："));
            cbKind = new JComboBox<String>(new String[]{"综合模糊查询", "按书名查询", "按出版社查询", "按图书类别查询"});
            row1.add(cbKind);
            row1.add(new JLabel("关键字："));
            row1.add(searchText);
            row1.add(btnQuery);
        }
        top.add(row1);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        if (role == 1) {
            btnAdd = new JButton("添加");
            btnEdit = new JButton("修改");
            btnDel = new JButton("删除");
            row2.add(btnAdd);
            row2.add(btnEdit);
            row2.add(btnDel);
            JLabel tip = new JLabel("提示：仅【编号】【分类】【状态】列可修改。");
            tip.setForeground(Color.GRAY);
            row2.add(tip);
        } else {
            JLabel tip = new JLabel("提示：本页用于按书名、按出版社、按图书类别查询图书。");
            tip.setForeground(Color.GRAY);
            row2.add(tip);
        }
        top.add(row2);
        add(top, BorderLayout.NORTH);

        tableModel = new BookTableModel(role == 1); // 自定义表格模型，区分管理员是否可编辑
        table = new JTable(tableModel);
        table.setRowHeight(24);
        add(new JScrollPane(table), BorderLayout.CENTER);

        loadData("");

        
        btnQuery.addActionListener(new ActionListener() {// 查询事件
            public void actionPerformed(ActionEvent e) {
                doQuery(); // 触发查询方法
            }
        });
        
        cbKind.addActionListener(new ActionListener() {// 切换查询字段/状态时自动重新查询
            public void actionPerformed(ActionEvent e) {
                if (isDisplayable()) doQuery();
            }
        });

        if (role == 1) {
            cbStatus.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    if (isDisplayable()) doQuery();
                }
            });
            btnBorrow = null;
            btnReturn = null;
            btnAdd.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    Window w = SwingUtilities.getWindowAncestor(BookPanel.this);
                    if (w != null) w.dispose();
                    new BookAddFrame(acc, uname).setVisible(true); // 打开新增图书窗口
                }
            });
            btnEdit.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    doEdit(); // 批量修改图书
                }
            });
            btnDel.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    doDelete(); // 删除图书记录
                }
            });
        }
    }

    public void reload() {
        doQuery(); // 接口刷新方法，重新查询加载数据
    }

    private void doQuery() {
        loadData(searchText.getText().trim());
    }

    private void loadData(String key) {
        String kw = key == null ? "" : key.trim();
        int kind = cbKind == null ? 0 : cbKind.getSelectedIndex();
        StringBuilder sql = new StringBuilder("select bid,bname,author,press,ISBN,cname,status from vbook where 1=1"); // 基于视图 vbook 查询
        List<Object> params = new ArrayList<Object>(); // 存放预编译参数，防止注入
        if (!kw.equals("")) {
            String like = "%" + kw + "%"; // 模糊查询通配符
            if (kind <= 0) {
                sql.append(" and (bname like ? or press like ? or cname like ?)");
                params.add(like);
                params.add(like);
                params.add(like);
            } else if (kind == 1) {
                sql.append(" and bname like ?"); // 书名模糊
                params.add(like);
            } else if (kind == 2) {
                sql.append(" and press like ?"); // 出版社模糊
                params.add(like);
            } else {
                sql.append(" and cname like ?"); // 分类名模糊
                params.add(like);
            }
        }
        if (role == 1 && cbStatus != null && cbStatus.getSelectedIndex() > 0) {
            sql.append(" and status = ?");
            params.add(cbStatus.getSelectedItem());
        }
        sql.append(" order by bid"); // 按图书编号升序

        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            tableModel.clearData(); // 清空旧表格数据
            pst = conn.prepareStatement(sql.toString());
            for (int i = 0; i < params.size(); i++) {
                pst.setObject(i + 1, params.get(i)); // 依次给占位符赋值
            }
            rs = pst.executeQuery(); // 执行查询，返回结果集
            while (rs.next()) { // 遍历结果集封装行数据
                Object[] row = {
                        rs.getInt("bid"),
                        rs.getString("bname"),
                        rs.getString("author"),
                        rs.getString("press"),
                        rs.getString("ISBN"),
                        rs.getString("cname"),
                        rs.getString("status")
                };
                tableModel.addRow(row);
            }
            tableModel.clearEditedIndex();
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 依次关闭结果集、语句、连接
        }
    }

    private void doEdit() {
        if (table.getCellEditor() != null) {
            table.getCellEditor().stopCellEditing(); // 结束单元格编辑，保存表格内输入
        }
        int[] editedIndexs = tableModel.getEditedIndex(); // 教材写法：只取被修改过的行号
        if (editedIndexs.length == 0) {
            UiUtil.info(this, "没有需要保存的修改");
            return;
        }
        List<Integer> valid = new ArrayList<Integer>();// 过滤掉因重新加载已不存在的行号
        for (int i = 0; i < editedIndexs.length; i++) {
            int r = editedIndexs[i];
            if (r >= 0 && r < tableModel.getRowCount()) valid.add(r);
        }
        if (valid.isEmpty()) {
            tableModel.clearEditedIndex();
            UiUtil.info(this, "没有需要保存的修改");
            return;
        }
        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        PreparedStatement pstCid = null;
        PreparedStatement pstBorrow = null;
        ResultSet rs = null;
        try {
            pstCid = conn.prepareStatement("select cid from btype where cname=?"); // 表格“分类”列显示分类名，需换成外键 cid
            pstBorrow = conn.prepareStatement("select count(*) from borrow where bid=?"); // 统计某图书的借阅记录数
            pst = conn.prepareStatement("update book set bid=?, cid=?, status=? where bid=?"); // 只允许改编号、分类、状态
            for (int i = 0; i < valid.size(); i++) { // 只对改动过的行组装批处理
                int index = valid.get(i);
                int oldBid = Integer.parseInt(String.valueOf(tableModel.getOriginalValueAt(index, 0)).trim()); // 数据库中的原编号，用于定位要改的记录
                int newBid;
                try {
                    newBid = Integer.parseInt(String.valueOf(table.getValueAt(index, 0) == null ? "" : table.getValueAt(index, 0)).trim()); // 表格中新填的编号
                } catch (NumberFormatException ex) {
                    UiUtil.error(this, "修改失败：图书编号必须是数字");
                    return;
                }
                String cname = String.valueOf(table.getValueAt(index, 5) == null ? "" : table.getValueAt(index, 5)).trim(); // 新分类名称
                String status = String.valueOf(table.getValueAt(index, 6) == null ? "" : table.getValueAt(index, 6)).trim(); // 新状态
                if (newBid != oldBid) { // 改了主键编号：先检查是否被借阅记录引用，有引用则外键不允许改
                    pstBorrow.setInt(1, oldBid);
                    rs = pstBorrow.executeQuery();
                    rs.next();
                    int cnt = rs.getInt(1);
                    rs.close();
                    rs = null;
                    if (cnt > 0) {
                        UiUtil.error(this, "修改失败：图书编号 " + oldBid + " 存在 " + cnt + " 条借阅记录，不能修改编号（外键参照完整性）！");
                        return;
                    }
                }
                pstCid.setString(1, cname);
                rs = pstCid.executeQuery();
                if (!rs.next()) { // 分类名必须是分类表中已存在的记录
                    rs.close();
                    rs = null;
                    UiUtil.error(this, "修改失败：分类“" + cname + "”不存在，请核对图书类别表中的分类名称！");
                    return;
                }
                int cid = rs.getInt("cid");
                rs.close();
                rs = null;
                pst.setInt(1, newBid);
                pst.setInt(2, cid);
                pst.setString(3, status); // 状态（非法值触发 CHECK 约束提示）
                pst.setInt(4, oldBid); // 用原编号定位记录，因此编号本身也能改
                pst.addBatch(); // 加入批处理队列
            }
            pst.executeBatch(); // 批量提交多条更新语句
            tableModel.clearEditedIndex(); // 清空修改标记
            UiUtil.info(this, "修改成功");
            loadData(searchText.getText().trim());
        } catch (SQLException e) { // 数据库异常（如状态不符合 CHECK、编号重复 2627、被外键引用 547）
            UiUtil.error(this, "修改失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, pstCid, pstBorrow, conn);
        }
    }


    private void doDelete() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            UiUtil.info(this, "请先选中要删除的行");
            return;
        }
        boolean ok = UiUtil.confirm(this, "确认删除选中的 " + rows.length + " 条图书记录？\n若图书存在借阅记录，将因参照完整性约束（外键）而无法删除。"); // bid 恢复为借阅表外键，有借阅记录的图书不能删除
        if (!ok) return;

        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("delete from book where bid=?");
            for (int i = 0; i < rows.length; i++) {
                int bid = Integer.parseInt(table.getValueAt(rows[i], 0).toString());
                pst.setInt(1, bid);
                pst.addBatch(); // 批量删除
            }
            pst.executeBatch();
            UiUtil.info(this, "删除成功");
            loadData(searchText.getText().trim());
        } catch (SQLException e) { // 被 borrow 引用时触发外键错误
            UiUtil.error(this, "删除失败：" + DBUtil.friendlyMessage(e)); // 翻译参照完整性错误
        } finally {
            DBUtil.close(pst, conn);
        }
    }

    private void doBorrow() { // 借书：对选中的图书调用 BorrowService（内部调用存储过程 spborrow）
        int row = table.getSelectedRow();
        if (row < 0) {
            UiUtil.info(this, "请先选中要借阅的图书");
            return;
        }
        int bid = Integer.parseInt(table.getValueAt(row, 0).toString());
        String msg = BorrowService.borrow(acc, bid);
        if (msg == null) {
            UiUtil.info(this, "借书成功！\n图书编号：" + bid + "\n借阅人：" + acc + "\n请到【我的借阅记录】查看借阅信息。");
        } else {
            UiUtil.error(this, msg);
        }
        loadData(searchText.getText().trim());
    }

    private void doReturn() { // 还书：对选中的图书调用 BorrowService（内部调用存储过程 spreturn）
        int row = table.getSelectedRow();
        if (row < 0) {
            UiUtil.info(this, "请先选中要归还的图书");
            return;
        }
        int bid = Integer.parseInt(table.getValueAt(row, 0).toString());
        String msg = BorrowService.returnBook(acc, bid);
        if (msg != null && msg.startsWith("还书成功")) {
            UiUtil.info(this, msg);
        } else {
            UiUtil.error(this, msg == null ? "还书失败" : msg);
        }
        loadData(searchText.getText().trim());
    }
}
