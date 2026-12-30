package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;

public class BookAddFrame extends JFrame {
    private JTextField txtBid, txtCid, txtIsbn;
    private JButton btnOk, btnCancel;
    private String adminAcc;
    private String adminName;

    public BookAddFrame() {// 保留原无参构造方法
        this("admin", "管理员");
    }

    public BookAddFrame(String adminAcc, String adminName) {
        this.adminAcc = adminAcc;
        this.adminName = adminName;
        setTitle("新增图书（图书入库）");
        setSize(460, 280);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        Container cont = getContentPane();
        cont.setLayout(new BorderLayout());

        JLabel tip = new JLabel("<html>提示：只需填写图书编号、分类编号和 ISBN；书名、作者、出版社由 ISBN 自动取自图书版权表，不在本窗口填写。</html>");
        tip.setForeground(Color.DARK_GRAY);
        tip.setBorder(BorderFactory.createEmptyBorder(8, 10, 0, 10));
        cont.add(tip, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(4, 2, 5, 10));
        UiUtil.pad(form, 8, 10, 8, 10);

        form.add(new JLabel("图书编号(主键)："));
        txtBid = new JTextField(12);
        form.add(txtBid);

        form.add(new JLabel("分类编号(外键)："));
        txtCid = new JTextField(12);
        form.add(txtCid);

        form.add(new JLabel("ISBN(外键)："));
        txtIsbn = new JTextField(12);
        form.add(txtIsbn);

        btnOk = new JButton("添加");
        btnCancel = new JButton("取消");
        form.add(btnOk);
        form.add(btnCancel);
        cont.add(form, BorderLayout.CENTER);

        btnOk.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                doAdd(); // 调用图书新增逻辑
            }
        });

        btnCancel.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                new MainFrame(1, adminAcc, adminName).setVisible(true);
                dispose(); // 关闭当前新增窗口
            }
        });
    }

    private void doAdd() {
        String sBid = txtBid.getText().trim();
        String sCid = txtCid.getText().trim();
        String isbn = txtIsbn.getText().trim();
        if (sBid.equals("") || sCid.equals("")) {
            UiUtil.error(this, "图书编号和分类编号不能为空，且必须是整数！");
            return;
        }
        if (isbn.equals("")) {
            UiUtil.error(this, "ISBN 不能为空!"); // ISBN 是外键，也是取书名的依据
            return;
        }
        int bid, cid;
        try {
            bid = Integer.parseInt(sBid); // 字符串转整型，图书编号
            cid = Integer.parseInt(sCid); // 字符串转整型，分类编号
        } catch (NumberFormatException e) {
            UiUtil.error(this, "图书编号和分类编号必须是整数！");
            return;
        }
        // 书名、作者、出版社不显示在界面，书名固定由版权表 binfo 按 ISBN 自动取值
        String bname = null;
        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            pst = conn.prepareStatement("select bname from binfo where ISBN=?");
            pst.setString(1, isbn); // 参数化查询，防止 SQL 注入
            rs = pst.executeQuery();
            if (!rs.next()) { // 版权表无此 ISBN，插入会触发外键错误，这里先给友好提示
                UiUtil.error(this, "该 ISBN 尚未登记版权，请先到【图书版权管理】新增版权信息！");
                return;
            }
            bname = rs.getString("bname"); // 固定取版权表的书名
        } catch (SQLException e) {
            UiUtil.error(this, "查询版权信息失败：" + DBUtil.friendlyMessage(e));
            return;
        } finally {
            DBUtil.close(rs, pst, conn);
        }

        conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        try {// stock 默认 1，status 默认可借阅，和数据库约束匹配
            String sql = "insert into book(bid,bname,stock,status,cid,ISBN) values(?,?,1,'可借阅',?,?)";
            pst = conn.prepareStatement(sql); // PreparedStatement预编译SQL，防止SQL注入
            pst.setInt(1, bid); 
            pst.setString(2, bname); // 书名自动来自版权表，不需要手工录入
            pst.setInt(3, cid); 
            pst.setString(4, isbn); 
            pst.executeUpdate(); 

            UiUtil.info(this, "添加成功！");
            new MainFrame(1, adminAcc, adminName).setVisible(true);
            dispose();
        } catch (SQLException e) { // 数据库异常：主键重复/外键/CHECK 等
            // 主键重复→实体完整性；外键不存在→参照完整性；状态非法→CHECK 约束，均由 friendlyMessage 翻译
            UiUtil.error(this, "添加失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn); // 释放PreparedStatement和连接资源
        }
    }
}
