package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;

// 管理员：读者种类管理（借阅时间不同、借阅量不同 → rtype 表 tid / tname / maxnum / days）
public class ReaderTypePanel extends JPanel implements Reloadable {
    private JTextField txtKey; // 搜索输入框，支持按类型名称、编号模糊查询
    private JTable table; // 表格组件，展示读者类型数据
    private DefaultTableModel model; // 表格模型，MVC思想，数据和视图分离
    private JButton btnQuery, btnAdd, btnEdit, btnDel; // 按钮，对应查询、新增、修改、删除CRUD操作

    public ReaderTypePanel() {
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new GridLayout(2, 1));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row1.add(new JLabel("类型名称/编号："));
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
        JLabel tip = new JLabel("提示：最大借阅数量限制读者同时可借本数，借阅天数决定借期。"); // 数据库参照完整性知识点，外键级联置空规则
        tip.setForeground(Color.GRAY);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        row2.add(tip);
        top.add(row2);
        add(top, BorderLayout.NORTH);

        model = UiUtil.readOnlyModel("类型编号", "读者类型名称", "最大借阅数量(本)", "借阅天数(天)"); // 只读模型，禁止直接在表格修改，统一走弹窗校验
        table = UiUtil.readOnlyTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER);

        btnQuery.addActionListener(new ActionListener() { // Swing事件监听机制，点击按钮触发查询
            public void actionPerformed(ActionEvent e) { loadData(); }
        });
        btnAdd.addActionListener(new ActionListener() { // 新增按钮，传入null标记新增模式
            public void actionPerformed(ActionEvent e) { showDialog(null, null, null, null, false); }
        });
        btnEdit.addActionListener(new ActionListener() { // 修改按钮，先判断选中行，取出原有数据传入弹窗回填
            public void actionPerformed(ActionEvent e) {
                int r = table.getSelectedRow();
                if (r < 0) { UiUtil.info(ReaderTypePanel.this, "请先选中要修改的读者类型"); return; }
                showDialog((Integer) model.getValueAt(r, 0), (String) model.getValueAt(r, 1),
                        (Integer) model.getValueAt(r, 2), (Integer) model.getValueAt(r, 3), true);
            }
        });
        btnDel.addActionListener(new ActionListener() { // 删除按钮，调用独立删除方法，业务解耦
            public void actionPerformed(ActionEvent e) { doDelete(); }
        });
        loadData(); // 页面初始化加载数据
    }

    public void reload() {
        loadData(); // 统一刷新接口，满足Reloadable规范
    }

    private void loadData() { // 查询读者类型：名称或编号模糊匹配
        Connection conn = DBUtil.getConn(); // 通过工具类获取数据库连接，统一管理连接
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null; // 预编译语句，防止SQL注入，数据库安全知识点
        ResultSet rs = null; // 结果集，接收select返回的多行记录
        try {
            model.setRowCount(0); // 清空旧数据，避免新旧数据叠加
            pst = conn.prepareStatement("select tid,tname,maxnum,days from rtype where (tname like ? or cast(tid as varchar(20)) like ?) order by tid"); // cast函数转换类型，实现编号模糊匹配；order by保证结果有序
            String like = "%" + txtKey.getText().trim() + "%"; // %是SQL通配符，实现模糊查询；trim去除多余空格
            pst.setString(1, like);
            pst.setString(2, like);
            rs = pst.executeQuery(); // executeQuery专门用于查询语句，返回结果集
            while (rs.next()) { // rs.next()移动游标，循环遍历结果集标准写法
                model.addRow(new Object[]{rs.getInt("tid"), rs.getString("tname"), rs.getInt("maxnum"), rs.getInt("days")});
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // finally释放资源，无论是否异常都关闭连接，防止连接泄漏
        }
    }

    private void showDialog(Integer oldTid, String tname, Integer maxnum, Integer days, boolean edit) {
        JTextField tfTid = new JTextField(oldTid == null ? "" : oldTid.toString(), 10);
        JTextField tfTname = new JTextField(tname == null ? "" : tname, 10);
        JTextField tfMax = new JTextField(maxnum == null ? "" : maxnum.toString(), 10);
        JTextField tfDays = new JTextField(days == null ? "" : days.toString(), 10);
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 8));
        UiUtil.pad(p, 10, 15, 10, 15);
        p.add(new JLabel("类型编号（主键）：")); p.add(tfTid);
        p.add(new JLabel("读者类型名称：")); p.add(tfTname);
        p.add(new JLabel("最大借阅数量(本)：")); p.add(tfMax);
        p.add(new JLabel("借阅天数(天)：")); p.add(tfDays);

        while (true) { // 循环弹窗，校验不通过不关闭窗口
            int opt = JOptionPane.showConfirmDialog(this, p, edit ? "修改读者类型" : "新增读者类型", JOptionPane.OK_CANCEL_OPTION);
            if (opt != JOptionPane.OK_OPTION) return;
            int newTid, newMax, newDays;
            String newName = tfTname.getText().trim();
            try {
                newTid = Integer.parseInt(tfTid.getText().trim());
                newMax = Integer.parseInt(tfMax.getText().trim());
                newDays = Integer.parseInt(tfDays.getText().trim());
            } catch (NumberFormatException ex) { // 捕获数字转换异常，校验输入格式
                UiUtil.error(this, "编号、最大借阅数量、借阅天数都必须是整数！");
                continue;
            }
            if (newName.equals("")) { UiUtil.error(this, "读者类型名称不能为空！"); continue; } // 业务层非空校验，对应数据库NOT NULL实体完整性约束
            if (newMax <= 0 || newDays <= 0) { UiUtil.error(this, "最大借阅数量和借阅天数必须大于 0！"); continue; } // 业务逻辑约束，借阅数量、天数不能为负数或0

            Connection conn = DBUtil.getConn();
            if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
            PreparedStatement pst = null;
            try {
                if (edit) {
                    pst = conn.prepareStatement("update rtype set tid=?, tname=?, maxnum=?, days=? where tid=?"); // update更新语句，where按原主键定位记录，支持修改主键值
                    pst.setInt(1, newTid); pst.setString(2, newName); pst.setInt(3, newMax); pst.setInt(4, newDays); pst.setInt(5, oldTid);
                } else {
                    pst = conn.prepareStatement("insert into rtype(tid,tname,maxnum,days) values(?,?,?,?)"); // insert新增语句，插入一条新的读者类型记录
                    pst.setInt(1, newTid); pst.setString(2, newName); pst.setInt(3, newMax); pst.setInt(4, newDays);
                }
                pst.executeUpdate(); // executeUpdate用于insert、update、delete，返回受影响行数
                UiUtil.info(this, edit ? "修改成功！" : "新增成功！");
                loadData(); // 保存完成刷新表格，同步数据库最新状态
                return;
            } catch (SQLException e) { // 捕获SQL异常，常见为主键重复冲突、约束不满足
                UiUtil.error(this, (edit ? "修改失败：" : "新增失败：") + DBUtil.friendlyMessage(e)); // 转换数据库原始异常为友好提示，对应实体完整性冲突
            } finally {
                DBUtil.close(pst, conn);
            }
        }
    }

    private void doDelete() {
        int r = table.getSelectedRow();
        if (r < 0) { UiUtil.info(this, "请先选中要删除的读者类型"); return; }
        int tid = (Integer) model.getValueAt(r, 0);
        String tname = String.valueOf(model.getValueAt(r, 1));
        if (!UiUtil.confirm(this, "确认删除读者类型【" + tname + "】（编号 " + tid + "）？\n删除后，属于该类型的读者会被置为“未分配类型”，将无法借书。")) return; // 删除前二次确认，防止误删，同时说明外键SET NULL效果
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("delete from rtype where tid=?"); // 根据主键删除记录，定位精准
            pst.setInt(1, tid);
            pst.executeUpdate();
            UiUtil.info(this, "删除成功！该类型读者已置为未分配类型。");
            loadData();
        } catch (SQLException e) {
            UiUtil.error(this, "删除失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn);
        }
    }
}
