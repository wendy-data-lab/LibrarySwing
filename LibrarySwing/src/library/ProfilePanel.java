package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.*;


public class ProfilePanel extends JPanel implements Reloadable {// 读者：个人信息查询 / 修改个人信息
    private String acc;
    private JTextField txtAcc, txtName, txtPhone;
    private JComboBox<String> cbSex;
    private JPasswordField txtPwd, txtPwd2;
    private JLabel lblType, lblStatus;
    private JButton btnSave, btnReset;

    public ProfilePanel(String acc) {
        this.acc = acc; // 保存当前读者账号，作为查询和修改的唯一标识
        setLayout(new BorderLayout());

        JPanel form = new JPanel(new GridLayout(0, 2, 10, 10));
        UiUtil.pad(form, 20, 40, 10, 40); // 设置表单内边距

        form.add(new JLabel("读者账号："));
        txtAcc = new JTextField(16);
        txtAcc.setEditable(false); // 账号设为不可编辑，主键不允许修改
        txtAcc.setBackground(new Color(240, 240, 240)); // 灰色背景区分只读框
        form.add(txtAcc);

        form.add(new JLabel("读者类型及借阅权限："));
        lblType = new JLabel("");
        form.add(lblType);

        form.add(new JLabel("账号状态："));
        lblStatus = new JLabel("");
        form.add(lblStatus);

        form.add(new JLabel("姓名："));
        txtName = new JTextField(16);
        form.add(txtName);

        form.add(new JLabel("性别："));
        cbSex = new JComboBox<String>(new String[]{"男", "女"}); // 下拉选择性别
        form.add(cbSex);

        form.add(new JLabel("电话："));
        txtPhone = new JTextField(16);
        form.add(txtPhone);

        form.add(new JLabel("新密码（留空表示不修改）："));
        txtPwd = new JPasswordField(16);
        form.add(txtPwd);

        form.add(new JLabel("确认新密码："));
        txtPwd2 = new JPasswordField(16);
        form.add(txtPwd2);

        add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout());
        btnSave = new JButton("保存修改");
        btnReset = new JButton("重置");
        btns.add(btnSave);
        btns.add(btnReset);
        JLabel tip = new JLabel("提示：账号为主键不可修改；修改后借阅记录、借书权限仍与账号关联。");
        tip.setForeground(Color.GRAY);
        btns.add(tip);
        add(btns, BorderLayout.SOUTH);

        btnSave.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                doSave();
            }
        });
        btnReset.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                reload(); // 重置，重新从数据库加载原始信息
            }
        });

        reload(); // 面板初始化时加载一次读者信息
    }

    public void reload() {
        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {// 左连接读者类型表，同时读取读者权限信息；coalesce 处理空状态
            pst = conn.prepareStatement(
                    "select r.acc, r.name, r.sex, r.phone, coalesce(nullif(r.status,''),'正常') as status, "
                    + "rt.tname, rt.maxnum, rt.days from reader r left join rtype rt on r.tid = rt.tid where r.acc = ?");
            pst.setString(1, acc);
            rs = pst.executeQuery();
            if (!rs.next()) {
                UiUtil.error(this, "未找到当前读者信息，请重新登录！");
                return;
            }
            txtAcc.setText(rs.getString("acc"));
            txtName.setText(rs.getString("name") == null ? "" : rs.getString("name"));
            String sex = rs.getString("sex");
            cbSex.setSelectedItem("女".equals(sex) ? "女" : "男");
            txtPhone.setText(rs.getString("phone") == null ? "" : rs.getString("phone"));
            String tname = rs.getString("tname");
            if (tname == null) {
                lblType.setText("未分配读者类型（不可借书，请联系管理员）");
            } else {
                lblType.setText(tname + "（最多借阅 " + rs.getInt("maxnum") + " 本 / 借期 " + rs.getInt("days") + " 天）");
            }
            lblStatus.setText(rs.getString("status"));
            txtPwd.setText("");
            txtPwd2.setText(""); // 加载完成清空密码框
        } catch (SQLException e) {
            UiUtil.error(this, "查询失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(rs, pst, conn); // 释放查询资源
        }
    }

    private void doSave() {
        String name = txtName.getText().trim();
        String phone = txtPhone.getText().trim();
        String sex = (String) cbSex.getSelectedItem();
        String pwd = new String(txtPwd.getPassword()).trim(); // getPassword 返回字符数组，转为字符串
        String pwd2 = new String(txtPwd2.getPassword()).trim();

        if (name.equals("")) {
            UiUtil.error(this, "姓名不能为空！"); // 对应 NOT NULL 约束
            return;
        }
        if (!pwd.equals(pwd2)) { // 两次输入密码一致性校验
            UiUtil.error(this, "两次输入的新密码不一致！");
            return;
        }
        if (!pwd.equals("") && pwd.length() > 30) {
            UiUtil.error(this, "密码长度不能超过 30 个字符！"); // 对应数据库 varchar(30) 长度限制
            return;
        }

        Connection conn = DBUtil.getConn();
        if (conn == null) {
            UiUtil.error(this, "数据库连接失败，请检查 SQL Server 服务是否已启动！");
            return;
        }
        PreparedStatement pst = null;
        try {
            String sql;
            if (pwd.equals("")) { // 密码为空：只更新基础信息，不修改密码
                sql = "update reader set name=?, sex=?, phone=? where acc=?";
            } else {
                sql = "update reader set name=?, sex=?, phone=?, pwd=? where acc=?"; // 密码不为空，同步更新密码字段
            }
            pst = conn.prepareStatement(sql);
            pst.setString(1, name);
            pst.setString(2, sex);
            pst.setString(3, phone.equals("") ? null : phone); // 电话为空存入数据库 null
            if (pwd.equals("")) {
                pst.setString(4, acc);
            } else {
                pst.setString(4, pwd);
                pst.setString(5, acc);
            }
            int n = pst.executeUpdate(); // executeUpdate 返回受影响行数
            if (n == 0) {
                UiUtil.error(this, "修改失败：未找到当前读者账号！");
                return;
            }
            UiUtil.info(this, pwd.equals("") ? "个人信息修改成功！" : "个人信息及密码修改成功！下次登录请使用新密码。");
            reload(); // 修改成功后刷新页面，展示最新数据
        } catch (SQLException e) {
            UiUtil.error(this, "修改失败：" + DBUtil.friendlyMessage(e));
        } finally {
            DBUtil.close(pst, conn);
        }
    }
}
