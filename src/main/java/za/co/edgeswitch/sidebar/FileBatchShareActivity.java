package za.co.edgeswitch.sidebar;

/** Unexported chooser for explicit selections from EdgeSwitch's own Files panel.
 * The public share receiver still requires an effective sender grant for every URI. */
public final class FileBatchShareActivity extends ShareWithActivity {
    static final String OPEN_MULTIPLE="open_multiple_selected_files";
    @Override protected boolean ownedSelection(){return true;}
    @Override protected String pickerTitle(){return getIntent().getBooleanExtra(OPEN_MULTIPLE,false)?"Open multiple files with":"Share with EdgeSwitch";}
}
