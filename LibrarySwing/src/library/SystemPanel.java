package library;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.Date;

public class SystemPanel extends JPanel implements Reloadable {
    private DefaultTableModel statusModel;
    private JTable statusTable;
    private JButton btnDisable, btnEnable, btnRefresh, btnBackup, btnRestore;
    private final File backupDir = new File("D:/LibraryBackup");

    public SystemPanel() {
        setLayout(new GridLayout(2, 1, 8, 8));
        UiUtil.pad(this, 10, 10, 10, 10);

        JPanel pStatus = new JPanel(new BorderLayout(0, 4));
        pStatus.setBorder(BorderFactory.createTitledBorder("修改用户状态 / 禁止借书"));
        JPanel sTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        sTop.add(new JLabel("选中读者后操作：状态设为“禁用”后，该读者登录仅可查询图书，不能借书；设为“正常”后恢复借阅。"));
        pStatus.add(sTop, BorderLayout.NORTH);

        statusModel = UiUtil.readOnlyModel("读者账号", "姓名", "账号状态", "当前在借(本)");
        statusTable = UiUtil.readOnlyTable(statusModel);
        pStatus.add(new JScrollPane(statusTable), BorderLayout.CENTER);

        JPanel sBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnDisable = new JButton("禁用借书(选中)");
        btnEnable = new JButton("恢复正常(选中)");
        btnRefresh = new JButton("刷新");
        sBtns.add(btnDisable);
        sBtns.add(btnEnable);
        sBtns.add(btnRefresh);
        pStatus.add(sBtns, BorderLayout.SOUTH);
        add(pStatus);

        JPanel pBackup = new JPanel(new BorderLayout(0, 4));
        pBackup.setBorder(BorderFactory.createTitledBorder("数据库备份 / 数据库恢复"));
        JLabel lbl = new JLabel("<html>备份：把 library 数据库完整备份为 .bak 文件（默认目录 D:/LibraryBackup）。<br>"
                + "恢复：选择 .bak 备份文件覆盖还原 library 数据库，将断开其他连接并回滚未提交事务，请谨慎操作。</html>");
        pBackup.add(lbl, BorderLayout.NORTH);
        JPanel bBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnBackup = new JButton("备份数据库...");
        btnRestore = new JButton("恢复数据库...");
        bBtns.add(btnBackup);
        bBtns.add(btnRestore);
        pBackup.add(bBtns, BorderLayout.CENTER);
        add(pBackup);

        btnRefresh.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { loadStatus(); }
        }); // 刷新按钮，重新加载读者状态表
        btnDisable.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { setStatus("禁用"); }
        }); // 设置读者状态为禁用，限制借阅权限
        btnEnable.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { setStatus("正常"); }
        }); // 恢复读者正常借阅权限
        btnBackup.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doBackup(); }
        }); // 触发数据库备份流程
        btnRestore.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { doRestore(); }
        }); // 触发数据库恢复流程

        reload();
    }

    public void reload() {
        loadStatus();
    } // 实现Reloadable接口，切换标签页自动刷新读者状态

    private void loadStatus() {
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null; // 使用预编译语句，防止SQL注入
        ResultSet rs = null; // 保存查询返回的读者信息结果集
        try {
            statusModel.setRowCount(0); // 清空旧表格数据，避免数据叠加
            pst = conn.prepareStatement(
                    "select r.acc, r.name, coalesce(nullif(r.status,''),'正常') as status, "
                    + "(select count(*) from borrow bw where bw.acc = r.acc and bw.returntime is null) as cur "
                    + "from reader r order by r.acc"); // coalesce处理空状态，子查询统计当前未归还图书数量
            rs = pst.executeQuery();
            while (rs.next()) { // 遍历结果集，逐行填入表格
                statusModel.addRow(new Object[]{rs.getString("acc"), rs.getString("name"), rs.getString("status"), rs.getInt("cur")});
            }
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 统一释放资源，防止数据库连接泄漏
        }
    }

    private void setStatus(String newStatus) {
        int r = statusTable.getSelectedRow();
        if (r < 0) { UiUtil.info(this, "请先选中一位读者"); return; }
        String acc = String.valueOf(statusModel.getValueAt(r, 0));
        String name = String.valueOf(statusModel.getValueAt(r, 1));
        String old = String.valueOf(statusModel.getValueAt(r, 2));
        if (old.equals(newStatus)) {
            UiUtil.info(this, "读者【" + name + "】当前已是“" + newStatus + "”状态");
            return;
        }
        String tip = "禁用".equals(newStatus) ? "禁用后该读者将不能借书（仍可登录查询）。" : "恢复正常后该读者可正常借书。";
        if (!UiUtil.confirm(this, "确认将读者【" + name + "】（账号 " + acc + "）状态由“" + old + "”改为“" + newStatus + "”？\n" + tip)) return;
        Connection conn = DBUtil.getConn();
        if (conn == null) { UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！"); return; }
        PreparedStatement pst = null;
        try {
            pst = conn.prepareStatement("update reader set status=? where acc=?"); // 更新读者状态，acc为主键定位单行
            pst.setString(1, newStatus);
            pst.setString(2, acc);
            pst.executeUpdate(); // 执行更新语句
            UiUtil.info(this, "修改成功！读者【" + name + "】状态已设为：" + newStatus + ("禁用".equals(newStatus) ? "（禁止借书）" : "（允许借书）"));
            loadStatus();
        } catch (SQLException e) {
            UiUtil.error(this, "修改失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn);
        }
    }

    private void doBackup() {
        if (!backupDir.exists()) backupDir.mkdirs(); // 备份目录不存在则自动创建
        String fname = "library_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".bak"; // 按时间戳生成备份文件名，避免覆盖
        JFileChooser fc = new JFileChooser(backupDir);
        fc.setDialogTitle("选择数据库备份文件保存位置");
        fc.setSelectedFile(new File(backupDir, fname));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        String path = fc.getSelectedFile().getAbsolutePath();
        if (!path.toLowerCase().endsWith(".bak")) path = path + ".bak"; // 自动补全bak后缀
        String err = BackupService.backup(path); // 调用独立备份工具类，执行SQL Server备份命令
        if (err == null) {
            UiUtil.info(this, "数据库备份成功！\n备份文件：" + path);
        } else {
            UiUtil.error(this, err + "\n提示：请确认目标目录存在且 SQL Server 服务账号对该目录有写入权限（也可改选 SQL Server 默认备份目录）。");
        }
    }

    private void doRestore() {
        if (!backupDir.exists()) backupDir.mkdirs();
        JFileChooser fc = new JFileChooser(backupDir);
        fc.setDialogTitle("选择要恢复的数据库备份文件（.bak）");
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        String path = fc.getSelectedFile().getAbsolutePath();
        if (!UiUtil.confirm(this, "恢复操作将用备份文件覆盖当前 library 数据库的全部数据，并断开其他数据库连接：\n" + path + "\n\n确认继续恢复？")) return;
        String err = BackupService.restore(path); // 调用恢复工具类，执行SQL Server还原命令，风险较高
        if (err == null) {
            UiUtil.info(this, "数据库恢复成功！\n已还原为备份文件中的数据。");
        } else {
            UiUtil.error(this, err + "\n提示：请确认备份文件路径存在且当前数据库账号具有 sysadmin 权限。");
        }
        loadStatus();
    }
}
