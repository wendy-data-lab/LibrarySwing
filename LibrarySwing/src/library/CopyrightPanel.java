package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.sql.*;

public class CopyrightPanel extends JPanel implements Reloadable {
    private JTextField txtKey;
    private JTable table;
    private DefaultTableModel model;
    private JButton btnQuery, btnAdd, btnEdit, btnDel;

    public CopyrightPanel() {
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("ISBN/书名/作者/出版社："));
        txtKey = new JTextField(14); // 输入查询关键词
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
        JLabel tip = new JLabel("提示：已被图书引用的 ISBN 不能修改或删除，图书入库前须先登记版权。");
        tip.setForeground(Color.GRAY);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(tip);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        model = UiUtil.readOnlyModel("ISBN", "书名", "作者", "出版社", "价格(元)");
        table = UiUtil.readOnlyTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER); // 表格放在滚动面板中

        btnQuery.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { loadData(); }
        });
        btnAdd.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { showDialog(null, null, null, null, null, false); }
        });
        btnEdit.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                int r = table.getSelectedRow();
                if (r < 0) { UiUtil.info(CopyrightPanel.this, "请先选中要修改的图书版权"); return; }
                String price = model.getValueAt(r, 4) == null ? "" : model.getValueAt(r, 4).toString();
                if ("—".equals(price)) price = "";
                showDialog((String) model.getValueAt(r, 0), (String) model.getValueAt(r, 1),
                        (String) model.getValueAt(r, 2), (String) model.getValueAt(r, 3), price, true);
            }
        });
        btnDel.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doDelete(); }
        });
        loadData(); // 页面初始化加载一次数据
    }

    public void reload() {
        loadData();
    }

    private void loadData() { // 多字段模糊查询，加载版权表数据
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            model.setRowCount(0); // 清空表格原有行，防止旧数据残留
            pst = conn.prepareStatement("select ISBN,bname,author,press,price from binfo where ISBN like ? or bname like ? or author like ? or press like ? order by ISBN");
            String like = "%" + txtKey.getText().trim() + "%"; // 拼接前后通配符，实现模糊匹配
            for (int i = 1; i <= 4; i++) pst.setString(i, like); // 四个查询字段使用同一个关键词
            rs = pst.executeQuery(); // 执行查询语句，得到结果集
            while (rs.next()) { // 循环遍历结果集每一行
                BigDecimal price = rs.getBigDecimal("price");
                model.addRow(new Object[]{
                        rs.getString("ISBN"),
                        rs.getString("bname"),
                        rs.getString("author") == null ? "" : rs.getString("author"), // 数据库null转为空字符串展示
                        rs.getString("press") == null ? "" : rs.getString("press"),
                        price == null ? "—" : UiUtil.fmtMoney(price) // 价格为空显示横线
                });
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 依次关闭结果集、语句、连接，释放资源
        }
    }

    private void showDialog(String oldIsbn, String bname, String author, String press, String price, boolean edit) {
        JTextField tfIsbn = new JTextField(oldIsbn == null ? "" : oldIsbn, 16);
        JTextField tfBname = new JTextField(bname == null ? "" : bname, 16);
        JTextField tfAuthor = new JTextField(author == null ? "" : author, 16);
        JTextField tfPress = new JTextField(press == null ? "" : press, 16);
        JTextField tfPrice = new JTextField(price == null ? "" : price, 16);
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 8));
        UiUtil.pad(p, 10, 15, 10, 15);
        p.add(new JLabel("ISBN（主键）：")); p.add(tfIsbn);
        p.add(new JLabel("书名：")); p.add(tfBname);
        p.add(new JLabel("作者：")); p.add(tfAuthor);
        p.add(new JLabel("出版社：")); p.add(tfPress);
        p.add(new JLabel("价格(元)： ")); p.add(tfPrice);

        while (true) { // 循环校验，直到输入合法或者取消
            int opt = JOptionPane.showConfirmDialog(this, p, edit ? "修改图书版权" : "新增图书版权", JOptionPane.OK_CANCEL_OPTION);
            if (opt != JOptionPane.OK_OPTION) return;
            String newIsbn = tfIsbn.getText().trim();
            String newBname = tfBname.getText().trim();
            String newAuthor = tfAuthor.getText().trim();
            String newPress = tfPress.getText().trim();
            String sPrice = tfPrice.getText().trim();
            if (newIsbn.equals("")) { UiUtil.error(this, "ISBN 不能为空！"); continue; }
            if (newBname.equals("")) { UiUtil.error(this, "书名不能为空！"); continue; }
            BigDecimal newPrice = null;
            if (!sPrice.equals("")) {
                try {
                    newPrice = new BigDecimal(sPrice);
                    if (newPrice.compareTo(BigDecimal.ZERO) < 0) { UiUtil.error(this, "价格不能为负数！"); continue; }
                    newPrice = newPrice.setScale(2, java.math.RoundingMode.HALF_UP); // 保留两位小数，四舍五入
                } catch (NumberFormatException ex) {
                    UiUtil.error(this, "价格格式不正确，请输入数字（如 36.00）！"); continue;
                }
            }
            if (newIsbn.length() > 30 || newBname.length() > 50 || newAuthor.length() > 30 || newPress.length() > 50) {
                UiUtil.error(this, "输入内容超出字段长度限制（ISBN≤30、书名≤50、作者≤30、出版社≤50）！");
                continue;
            }

            Connection conn = DBUtil.getConn();
            if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
            PreparedStatement pst = null;
            try {
                if (edit) {
                    pst = conn.prepareStatement("update binfo set ISBN=?, bname=?, author=?, press=?, price=? where ISBN=?");
                    pst.setString(1, newIsbn);
                    pst.setString(2, newBname);
                    pst.setString(3, newAuthor.equals("") ? null : newAuthor); // 空字符串存入数据库改为null
                    pst.setString(4, newPress.equals("") ? null : newPress);
                    if (newPrice == null) pst.setNull(5, Types.DECIMAL); else pst.setBigDecimal(5, newPrice);
                    pst.setString(6, oldIsbn); // 使用原来的ISBN定位待修改记录
                } else {
                    pst = conn.prepareStatement("insert into binfo(ISBN,bname,author,press,price) values(?,?,?,?,?)");
                    pst.setString(1, newIsbn);
                    pst.setString(2, newBname);
                    pst.setString(3, newAuthor.equals("") ? null : newAuthor);
                    pst.setString(4, newPress.equals("") ? null : newPress);
                    if (newPrice == null) pst.setNull(5, Types.DECIMAL); else pst.setBigDecimal(5, newPrice);
                }
                pst.executeUpdate(); // 执行新增或修改操作
                UiUtil.info(this, edit ? "修改成功！" : "新增成功！");
                loadData(); // 刷新表格
                return;
            } catch (SQLException e) {
                UiUtil.error(this, (edit ? "修改失败：" : "新增失败：") + DBUtil.friendlyMessage(e));
            } finally {
                DBUtil.close(pst, conn);
            }
        }
    }

    private void doDelete() { // 删除版权记录方法
        int r = table.getSelectedRow();
        if (r < 0) { UiUtil.info(this, "请先选中要删除的图书版权"); return; }
        String isbn = String.valueOf(model.getValueAt(r, 0));
        String bname = String.valueOf(model.getValueAt(r, 1));
        if (!UiUtil.confirm(this, "确认删除图书版权《" + bname + "》（ISBN：" + isbn + "）？\n若仍有图书引用该 ISBN，将因参照完整性约束而无法删除。")) return;
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("delete from binfo where ISBN=?");
            pst.setString(1, isbn);
            pst.executeUpdate(); // 执行删除语句
            UiUtil.info(this, "删除成功！");
            loadData(); // 删除后刷新表格
        } catch (SQLException e) {
            UiUtil.error(this, "删除失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn);
        }
    }
}
