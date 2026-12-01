package dev.robocode.tankroyale.gui.ui.rumble

import dev.robocode.tankroyale.gui.ui.components.RcToolTip
import java.awt.Dimension
import java.awt.event.MouseEvent
import javax.swing.JTable
import javax.swing.JToolTip
import javax.swing.ListSelectionModel
import javax.swing.table.AbstractTableModel

/**
 * One row of the Download bots table: whether it has a box, whether the box can be changed and is ticked, and the texts
 * of its columns. [tip] is the license's meaning in plain words, shown when the pointer rests on the license.
 */
internal class DownloadTableRow(
    val name: String,
    val box: Boolean,
    val editable: Boolean,
    val ticked: Boolean,
    val version: String,
    val platform: String,
    val status: String,
    val license: String,
    val tip: String?,
    val onTick: (Boolean) -> Unit,
)

/** The bots of Download bots in columns, so a long list stays easy to read; only this table scrolls when it is long. */
internal class RumbleDownloadTable(headers: List<String>, private val rows: List<DownloadTableRow>) : JTable() {

    private val tableModel = object : AbstractTableModel() {
        override fun getRowCount() = rows.size
        override fun getColumnCount() = headers.size
        override fun getColumnName(column: Int) = headers[column]
        override fun getColumnClass(column: Int): Class<*> = if (column == 0) java.lang.Boolean::class.java else String::class.java
        override fun isCellEditable(row: Int, column: Int) = column == 0 && rows[row].editable
        override fun getValueAt(row: Int, column: Int): Any? = rows[row].let {
            when (column) {
                0 -> if (it.box) it.ticked else null
                1 -> it.name
                2 -> it.version
                3 -> it.platform
                4 -> it.status
                else -> it.license
            }
        }

        override fun setValueAt(value: Any?, row: Int, column: Int) {
            if (column == 0 && rows[row].editable) rows[row].onTick(value == true)
        }
    }

    init {
        model = tableModel
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        fillsViewportHeight = true
        autoResizeMode = AUTO_RESIZE_LAST_COLUMN
        columnModel.getColumn(0).apply { maxWidth = 28; minWidth = 28 }
        columnModel.getColumn(1).preferredWidth = 150
        columnModel.getColumn(2).preferredWidth = 70
        columnModel.getColumn(3).apply { preferredWidth = 90; minWidth = 90 }
        columnModel.getColumn(4).preferredWidth = 170
        columnModel.getColumn(5).preferredWidth = 90
        // A row without a box shows an empty cell rather than an unticked box it cannot change.
        val box = getDefaultRenderer(java.lang.Boolean::class.java)
        val text = getDefaultRenderer(String::class.java)
        setDefaultRenderer(java.lang.Boolean::class.java) { table, value, selected, focused, row, column ->
            if (value == null) text.getTableCellRendererComponent(table, "", selected, focused, row, column)
            else box.getTableCellRendererComponent(table, value, selected, focused, row, column)
        }
    }

    /** The height of [visibleRows] rows and the header, so the table shows that many before it scrolls. */
    fun heightFor(visibleRows: Int): Int = rowHeight * visibleRows.coerceAtLeast(1) + (tableHeader?.preferredSize?.height ?: 0) + 4

    override fun getPreferredScrollableViewportSize(): Dimension = Dimension(super.getPreferredScrollableViewportSize().width, heightFor(minOf(rows.size, 12)))

    override fun createToolTip(): JToolTip = RcToolTip()

    override fun getToolTipText(event: MouseEvent): String? {
        val row = rowAtPoint(event.point)
        val column = columnAtPoint(event.point)
        if (row < 0 || column < 0) return null
        return when (column) {
            5 -> rows[row].tip
            4 -> rows[row].status
            else -> null
        }
    }
}
