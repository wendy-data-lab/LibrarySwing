package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;


public class BookTypePanel extends JPanel implements Reloadable { // 实现刷新接口
    private JTextField txtKey;
    private JTable table;
    private DefaultTableModel model;
    private JButton btnQuery, btnAdd, btnEdit, btnDel;

    public BookTypePanel() {
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("类别名称/位置："));
        txtKey = new JTextField(12);
        row1.add(txtKey);
        btnQuery = new JButton("查询");
        btnAdd = new JButton("新增");
        btnEdit = new JButton("修改");
        btnDel = new JButton("删除");
        row1.add(btnQuery);
        row1.add(btnAdd);
        row1.add(btnEdit);
        row1.add(btnDel);
        top.add(row1);
        JLabel tip = new JLabel("提示：被图书引用的类别编号不能随意修改或删除"); // 外键说明
        tip.setForeground(Color.GRAY);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(tip);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        model = UiUtil.readOnlyModel("类别编号", "类别名称", "馆藏位置");
        table = UiUtil.readOnlyTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER);

        btnQuery.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { loadData(); }
        });
        btnAdd.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showDialog(null, null, null, false); }
        });
        btnEdit.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                int r = table.getSelectedRow();
                if (r < 0) { UiUtil.info(BookTypePanel.this, "请先选中要修改的图书类别"); return; }
                String pos = model.getValueAt(r, 2) == null ? "" : model.getValueAt(r, 2).toString();
                showDialog((Integer) model.getValueAt(r, 0), (String) model.getValueAt(r, 1), pos, true);
            }
        });
        btnDel.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doDelete(); }
        });
        loadData();
    }

    public void reload() {
        loadData(); // 接口刷新方法，重新加载类别数据
    }

    private void loadData() { // 查询类别：名称或位置模糊匹配
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            model.setRowCount(0); // 清空表格原有行
            pst = conn.prepareStatement("select cid,cname,pos from btype where (cname like ? or pos like ?) order by cid"); // 模糊查询 SQL
            String like = "%" + txtKey.getText().trim() + "%"; // 模糊查询通配符
            pst.setString(1, like);
            pst.setString(2, like);
            rs = pst.executeQuery(); // 执行查询获取结果集
            while (rs.next()) { // 遍历结果集封装行
                model.addRow(new Object[]{rs.getInt("cid"), rs.getString("cname"), rs.getString("pos") == null ? "" : rs.getString("pos")});
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 释放资源
        }
    }

    private void showDialog(Integer oldCid, String cname, String pos, boolean edit) {
        JTextField tfCid = new JTextField(oldCid == null ? "" : oldCid.toString(), 10);
        JTextField tfCname = new JTextField(cname == null ? "" : cname, 10);
        JTextField tfPos = new JTextField(pos == null ? "" : pos, 10);
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 8));
        UiUtil.pad(p, 10, 15, 10, 15);
        p.add(new JLabel("类别编号（主键）：")); p.add(tfCid);
        p.add(new JLabel("类别名称：")); p.add(tfCname);
        p.add(new JLabel("馆藏位置：")); p.add(tfPos);

        while (true) {
            int opt = JOptionPane.showConfirmDialog(this, p, edit ? "修改图书类别" : "新增图书类别", JOptionPane.OK_CANCEL_OPTION);
            if (opt != JOptionPane.OK_OPTION) return;
            int newCid;
            String newCname = tfCname.getText().trim();
            String newPos = tfPos.getText().trim();
            try {
                newCid = Integer.parseInt(tfCid.getText().trim()); // 校验类别编号为整型
            } catch (NumberFormatException ex) {
                UiUtil.error(this, "类别编号必须是整数！");
                continue;
            }
            if (newCname.equals("")) { UiUtil.error(this, "类别名称不能为空（实体完整性）！"); continue; } // NOT NULL 校验

            Connection conn = DBUtil.getConn();
            if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
            PreparedStatement pst = null;
            try {
                if (edit) {
                    pst = conn.prepareStatement("update btype set cid=?, cname=?, pos=? where cid=?"); // 按原编号更新，支持修改主键
                    pst.setInt(1, newCid); pst.setString(2, newCname); pst.setString(3, newPos.equals("") ? null : newPos); pst.setInt(4, oldCid);
                } else {
                    pst = conn.prepareStatement("insert into btype(cid,cname,pos) values(?,?,?)"); // 新增类别记录
                    pst.setInt(1, newCid); pst.setString(2, newCname); pst.setString(3, newPos.equals("") ? null : newPos);
                }
                pst.executeUpdate(); // 执行DML增改语句
                UiUtil.info(this, edit ? "修改成功！" : "新增成功！");
                loadData();
                return;
            } catch (SQLException e) { // 主键重复 / 外键约束等
                UiUtil.error(this, (edit ? "修改失败：" : "新增失败：") + DBUtil.friendlyMessage(e)); // 翻译完整性错误
            } finally {
                DBUtil.close(pst, conn);
            }
        }
    }

    private void doDelete() {
        int r = table.getSelectedRow();
        if (r < 0) { UiUtil.info(this, "请先选中要删除的图书类别"); return; }
        int cid = (Integer) model.getValueAt(r, 0);
        String cname = String.valueOf(model.getValueAt(r, 1));
        if (!UiUtil.confirm(this, "确认删除图书类别【" + cname + "】（编号 " + cid + "）？\n若该类别下仍有图书，将因参照完整性约束而无法删除。")) return; // 二次确认并提示外键限制
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("delete from btype where cid=?");
            pst.setInt(1, cid);
            pst.executeUpdate(); // 执行删除
            UiUtil.info(this, "删除成功！");
            loadData();
        } catch (SQLException e) { // 被 book.cid 引用会报外键错误
            UiUtil.error(this, "删除失败：" + DBUtil.friendlyMessage(e)); // 翻译参照完整性错误
        } finally {
            DBUtil.close(pst, conn);
        }
    }
}
