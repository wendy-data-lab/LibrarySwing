package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class RegisterFrame extends JFrame {
    private JTextField username; // 账号输入框，对应reader表acc字段，作为主键
    private JPasswordField password, passwordagain; // 密码输入框、二次确认密码框，密码使用JPasswordField提升安全性
    private JTextField name, phone; // 姓名、电话输入框
    private JRadioButton male, female; // 性别单选按钮
    private ButtonGroup bg; // 单选按钮组，实现互斥，同一时间只能选中一个
    private JComboBox<String> cbTid; // 下拉选择框，加载rtype里的读者类型
    private List<Integer> typeIds = new ArrayList<Integer>(); // 保存下拉框对应的tid主键，用来拿到外键值
    private JButton reg, cancel; // 注册按钮、取消按钮

    public RegisterFrame() {
        super();
        this.setSize(440, 400);
        this.setTitle("读者注册");
        this.setLocationRelativeTo(null);
        Container cont = getContentPane();
        cont.setLayout(new GridLayout(8, 2, 5, 5));

        cont.add(new JLabel("账号："));
        username = new JTextField(12);
        cont.add(username);

        cont.add(new JLabel("密码："));
        password = new JPasswordField(12);
        cont.add(password);

        cont.add(new JLabel("再输一次密码："));
        passwordagain = new JPasswordField(12);
        cont.add(passwordagain);

        cont.add(new JLabel("姓名："));
        name = new JTextField(12);
        cont.add(name);

        cont.add(new JLabel("电话："));
        phone = new JTextField(12);
        cont.add(phone);

        JPanel sex = new JPanel(new GridLayout(1, 2));
        male = new JRadioButton("男", true);
        female = new JRadioButton("女");
        bg = new ButtonGroup();
        bg.add(male);
        bg.add(female);
        sex.add(male);
        sex.add(female);
        cont.add(new JLabel("性别："));
        cont.add(sex);

        cont.add(new JLabel("读者类型：")); // 读者类型来自 rtype 表，决定最大借阅量与借期，是reader表的外键
        cbTid = new JComboBox<String>();
        loadTypes();
        cont.add(cbTid);

        reg = new JButton("注册");
        cancel = new JButton("取消");
        cont.add(reg);
        cont.add(cancel);

        reg.addActionListener(new ActionListener() { // 注册按钮绑定点击事件，Swing事件监听回调
            public void actionPerformed(ActionEvent e) {
                doRegister();
            }
        });

        cancel.addActionListener(new ActionListener() { // 取消按钮：跳转登录窗口，关闭当前注册窗口
            public void actionPerformed(ActionEvent e) {
                LoginFrame lf = new LoginFrame();
                lf.setVisible(true);
                dispose();
            }
        });
    }

    private void loadTypes() { // 加载读者类型下拉框，从rtype表查询所有类型，为外键选择提供数据
        typeIds.clear();
        cbTid.removeAllItems();
        Connection conn = DBUtil.getConn();
        if (conn == null) {
            cbTid.addItem("（数据库连接失败）");
            return;
        }
        PreparedStatement pst = null; // 预编译语句，防止SQL注入
        ResultSet rs = null; // 结果集，存放select查询返回的数据
        try {
            pst = conn.prepareStatement("select tid,tname,maxnum,days from rtype order by tid");
            rs = pst.executeQuery(); // executeQuery用于执行select查询，返回结果集
            while (rs.next()) { // 游标下移遍历每一行记录
                typeIds.add(rs.getInt("tid"));
                cbTid.addItem(rs.getInt("tid") + " - " + rs.getString("tname")
                        + "（限借" + rs.getInt("maxnum") + "本/" + rs.getInt("days") + "天）");
            }
        } catch (SQLException e) {
            cbTid.addItem("（加载读者类型失败）");
        } finally {
            DBUtil.close(rs, pst, conn); // 统一释放资源，避免数据库连接泄漏
        }
    }

    public void doRegister() {
        String acc = username.getText().trim();
        String pass = new String(password.getPassword()).trim(); // getPassword返回char[]，避免直接字符串引用被窃取
        String passAgain = new String(passwordagain.getPassword()).trim();
        String rname = name.getText().trim();
        String rphone = phone.getText().trim();
        String sex = male.isSelected() ? "男" : "女"; // 判断单选框选中状态，获取性别值
        Integer tid = null;
        int idx = cbTid.getSelectedIndex();
        if (idx >= 0 && idx < typeIds.size()) tid = typeIds.get(idx);

        if (acc.equals("") || pass.equals("")) {
            JOptionPane.showMessageDialog(this, "账号密码不能为空");
            return;
        }
        if (rname.equals("")) {
            JOptionPane.showMessageDialog(this, "姓名不能为空");
            return;
        }
        if (!pass.equals(passAgain)) { // 业务层校验，保证两次输入密码一致
            JOptionPane.showMessageDialog(this, "两次密码不一致！");
            return;
        }
        if (acc.length() > 30 || rname.length() > 30 || rphone.length() > 20 || pass.length() > 30) {
            JOptionPane.showMessageDialog(this, "输入内容超出字段长度限制（账号/姓名/密码≤30，电话≤20）！");
            return;
        }
        if (tid == null) {
            JOptionPane.showMessageDialog(this, "读者类型无效，请重新选择！");
            return;
        }

        Connection conn = DBUtil.getConn();
        if (conn == null) {
            JOptionPane.showMessageDialog(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        try {
            String sql = "insert into reader(acc,name,sex,phone,pwd,tid,status) values(?,?,?,?,?,?,'正常')"; // 占位符写法，预编译防注入
            pst = conn.prepareStatement(sql);
            pst.setString(1, acc);
            pst.setString(2, rname);
            pst.setString(3, sex);
            pst.setString(4, rphone.equals("") ? null : rphone); // 电话为空时存入null，允许该字段为空
            pst.setString(5, pass);
            pst.setInt(6, tid);
            pst.executeUpdate(); // executeUpdate用于insert、update、delete，执行增删改
            JOptionPane.showMessageDialog(this, "注册成功！请使用新账号登录。");
            LoginFrame lf = new LoginFrame();
            lf.setVisible(true);
            dispose();
        } catch (SQLException e) { // 捕获数据库异常，常见为主键重复、外键不存在等完整性冲突
            JOptionPane.showMessageDialog(this, "注册失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn);
        }
    }
}
