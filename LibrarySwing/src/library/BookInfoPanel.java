package library;

import javax.swing.*;
import java.awt.*;

public class BookInfoPanel extends JPanel implements Reloadable { // 实现Reloadable接口，支持刷新功能
    private JTabbedPane sub;

    public BookInfoPanel(String acc, String uname) {
        setLayout(new BorderLayout());
        sub = new JTabbedPane(); // 选项卡容器，用来放多个子面板
        sub.addTab("图书入库/修改状态", new BookPanel(1, acc, uname));
        sub.addTab("新增/修改图书版权", new CopyrightPanel());
        sub.addChangeListener(new javax.swing.event.ChangeListener() {
            public void stateChanged(javax.swing.event.ChangeEvent e) {
                Component c = sub.getSelectedComponent(); // 获取当前选中的选项卡面板
                if (c instanceof Reloadable) ((Reloadable) c).reload(); // 如果实现了刷新接口，切换时自动刷新
            }
        });
        add(sub, BorderLayout.CENTER);
    }

    public void reload() { // 实现接口的刷新方法
        Component c = sub.getSelectedComponent();
        if (c instanceof Reloadable) ((Reloadable) c).reload(); // 对外调用时，刷新当前选中选项卡
    }
}
