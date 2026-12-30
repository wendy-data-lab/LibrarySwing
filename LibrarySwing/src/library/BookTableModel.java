package library;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;


public class BookTableModel extends AbstractTableModel { // 自定义表格模型，继承表格抽象类，分离数据与视图
    public static final String[] HEADS = {"编号", "书名", "作者", "出版社", "ISBN", "分类", "状态"};

    private final boolean editable;
    private final List<Object[]> rows = new ArrayList<Object[]>(); // 存放表格全部行数据
    private final List<Object[]> origRows = new ArrayList<Object[]>(); // 保存从数据库查出的原始行，用于按原主键更新（编号等可能被改）
    private final Set<Integer> editedIndex = new LinkedHashSet<Integer>(); // 保存被修改过的行下标，自动去重

    public BookTableModel(boolean editable) {
        this.editable = editable;
    }

    public int getRowCount() {
        return rows.size(); // 返回总行数
    }

    public int getColumnCount() {
        return HEADS.length; // 返回总列数
    }

    public String getColumnName(int col) {
        return HEADS[col]; // 返回表头文字
    }

    public boolean isCellEditable(int row, int col) {
        return editable && (col == 0 || col == 5 || col == 6); // 权限控制：管理员只可修改编号(0)、分类(5)、状态(6)列
    }

    public Object getValueAt(int row, int col) {
        return rows.get(row)[col]; // 获取指定单元格数据
    }

    public void setValueAt(Object value, int row, int col) {
        rows.get(row)[col] = value;
        editedIndex.add(row); // 记录该行被修改
        fireTableCellUpdated(row, col); // 通知表格视图刷新该单元格
    }

    public void addRow(Object[] row) {// 查询结果逐行填充表格
        rows.add(row);
        origRows.add(row.clone()); // 同时保存原始值副本，修改时据此定位原记录
        fireTableRowsInserted(rows.size() - 1, rows.size() - 1); // 通知表格新增一行
    }

    public Object getOriginalValueAt(int row, int col) {
        return origRows.get(row)[col]; // 取该行在数据库中的原始值（未编辑前）
    }

    public void clearData() {// 重新查询前清空数据与修改标记
        rows.clear();
        origRows.clear();
        editedIndex.clear();
        fireTableDataChanged(); // 通知表格整体刷新
    }

    public int[] getEditedIndex() {
        int[] result = new int[editedIndex.size()];
        int i = 0;
        for (Integer idx : editedIndex) {
            result[i++] = idx;
        }
        return result; // 将集合转为数组返回修改行下标
    }

    public void clearEditedIndex() {
        editedIndex.clear(); // 清空修改记录
    }
}
