package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;

public class LoginFrame extends JFrame {
    private JTextField txtAcc;
    private JPasswordField txtPwd;
    private JComboBox<String> cbRole;
    private JButton btnLogin, btnReg;

    public LoginFrame() {
        setTitle("图书管理系统登录");
        setSize(340, 240);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); // 关闭窗口直接退出程序
        setLocationRelativeTo(null); // 窗口居中显示
        Container cont = getContentPane();
        cont.setLayout(new GridLayout(4, 2, 5, 10)); // 网格布局，4行2列，设置间距

        cont.add(new JLabel("账号："));
        txtAcc = new JTextField(15);
        cont.add(txtAcc);

        cont.add(new JLabel("密码："));
        txtPwd = new JPasswordField(15); // 密码框，输入内容隐藏
        cont.add(txtPwd);

        cont.add(new JLabel("身份："));
        String[] roles = {"管理员", "读者"};
        cbRole = new JComboBox<String>(roles); // 下拉选择框
        cont.add(cbRole);

        btnLogin = new JButton("登录");
        btnReg = new JButton("注册");
        cont.add(btnLogin);
        cont.add(btnReg);

        btnLogin.addActionListener(new ActionListener() { // 匿名内部类绑定登录按钮事件
            public void actionPerformed(ActionEvent e) {
                doLogin();
            }
        });

        btnReg.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                new RegisterFrame().setVisible(true); // 打开注册窗口
                dispose(); // 关闭当前登录窗口
            }
        });
    }

    private void doLogin() {
        String acc = txtAcc.getText().trim(); // 获取账号，trim作用是去除首尾空格
        String pwd = new String(txtPwd.getPassword()).trim(); // getPassword 返回字符数组，转为字符串
        String role = (String) cbRole.getSelectedItem(); // 获取下拉选中的身份
        if (acc.equals("") || pwd.equals("")) { // 账号密码非空校验
            JOptionPane.showMessageDialog(this, "账号和密码不能为空");
            return;
        }
        Connection conn = DBUtil.getConn();
        if (conn == null) {
            JOptionPane.showMessageDialog(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        ResultSet rs = null;

        try {
            if ("管理员".equals(role)) {
                String sql = "select aname from admin where acc=? and pwd=?"; // 参数化查询，防止SQL注入
                pst = conn.prepareStatement(sql);
                pst.setString(1, acc); // 给第一个占位符赋值账号
                pst.setString(2, pwd); // 给第二个占位符赋值密码
                rs = pst.executeQuery(); // 执行查询，返回结果集
                if (rs.next()) { // 查到一行记录，代表账号密码匹配
                    String aname = rs.getString("aname");
                    if (aname == null || aname.trim().equals("")) aname = "管理员";
                    JOptionPane.showMessageDialog(this, "管理员登录成功");
                    dispose();
                    new MainFrame(1, acc, aname).setVisible(true); // 打开管理员主界面
                } else {
                    JOptionPane.showMessageDialog(this, "该账号不是管理员或密码错误");
                }
            } else {
                String sql = "select name, status from reader where acc=? and pwd=?";
                pst = conn.prepareStatement(sql);
                pst.setString(1, acc);
                pst.setString(2, pwd);
                rs = pst.executeQuery();
                if (rs.next()) {
                    String name = rs.getString("name");
                    if (name == null || name.trim().equals("")) name = "读者";
                    String status = rs.getString("status");
                    boolean disabled = "禁用".equals(status) || "禁止借书".equals(status);
                    JOptionPane.showMessageDialog(this, disabled
                            ? "读者登录成功！\n注意：您的账号已被禁用，仅可查询图书，不能借书。"
                            : "读者登录成功");
                    dispose();
                    new MainFrame(0, acc, name).setVisible(true); // 打开读者主界面
                } else {
                    JOptionPane.showMessageDialog(this, "该账号不是读者或密码错误");
                }
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "登录异常：" + DBUtil.friendlyMessage(ex));
        } finally {
            DBUtil.close(rs, pst, conn); // finally 中统一关闭结果集、语句对象、连接，释放资源
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); // 设置为系统原生外观
        } catch (Exception ignore) {
        }
        new LoginFrame().setVisible(true); // 启动登录窗口
    }
}
