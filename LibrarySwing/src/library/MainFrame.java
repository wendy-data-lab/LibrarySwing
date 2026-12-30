package library;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

public class MainFrame extends JFrame {
    private int role;
    private String acc;
    private String uname;
    private JTabbedPane tabs;

    public MainFrame(int role) {
        this(role, role == 1 ? "admin" : "reader01", role == 1 ? "管理员" : "读者");
    }

    public MainFrame(int role, String acc, String uname) {
        this.role = role; // 保存用户身份标识：1管理员，0读者
        this.acc = acc; 
        this.uname = uname; 
        setTitle(role == 1 ? "图书管理系统 - 管理员：" + uname + "（" + acc + "）" : "图书管理系统 - 读者：" + uname + "（" + acc + "）");
        setSize(role == 1 ? 1180 : 1000, role == 1 ? 640 : 600); 
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        Container cont = getContentPane();
        cont.setLayout(new BorderLayout());

        // 顶部欢迎栏 + 退出登录按钮
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        JLabel welcome = new JLabel(role == 1
                ? "当前登录：管理员 " + uname + "（账号：" + acc + "）"
                : "当前登录：读者 " + uname + "（账号：" + acc + "）");
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD));
        header.add(welcome, BorderLayout.WEST);
        JButton btnLogout = new JButton("退出登录");
        btnLogout.addActionListener(new ActionListener() { // 注册动作监听器，响应点击事件
            public void actionPerformed(ActionEvent e) {
                if (!UiUtil.confirm(MainFrame.this, "确认退出登录并返回登录界面？")) return;
                dispose(); // 关闭当前主窗口
                new LoginFrame().setVisible(true); 
            }
        });
        header.add(btnLogout, BorderLayout.EAST);
        cont.add(header, BorderLayout.NORTH);

        tabs = new JTabbedPane(); // 标签页容器，用来放各个功能面板
        if (role == 1) {
            tabs.addTab("图书信息管理", new BookInfoPanel(acc, uname));
            tabs.addTab("书籍类别管理", new BookTypePanel());
            tabs.addTab("读者种类管理", new ReaderTypePanel()); // 不同读者种类借阅时间、借阅数量限制不同
            tabs.addTab("读者信息管理", new ReaderPanel());
            tabs.addTab("统计分析", new StatPanel()); // 各类统计图表，展示借阅、库存数据
            tabs.addTab("系统安全与维护", new SystemPanel()); // 账号状态管理、数据库备份恢复
        } else {
            tabs.addTab("图书信息查询", new BookPanel(0, acc, uname));
            tabs.addTab("借还书管理", new BorrowReturnPanel(acc));
            tabs.addTab("个人借阅记录查询", new MyBorrowPanel(acc));
            tabs.addTab("个人信息查询", new ProfilePanel(acc));
        }
        cont.add(tabs, BorderLayout.CENTER);

        tabs.addChangeListener(new javax.swing.event.ChangeListener() { // 监听标签切换事件
            public void stateChanged(javax.swing.event.ChangeEvent e) {
                Component c = tabs.getSelectedComponent();
                if (c instanceof Reloadable) { // 判断面板是否实现了刷新接口
                    ((Reloadable) c).reload(); // 调用刷新方法重新加载数据
                }
            }
        });
    }

    public int getRole() {
        return role;
    }

    public String getAcc() {
        return acc;
    }

    public String getUname() {
        return uname;
    }
}
