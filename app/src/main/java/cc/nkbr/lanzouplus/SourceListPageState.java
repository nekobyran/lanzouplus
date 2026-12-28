package cc.nkbr.lanzouplus;

import android.view.View;
import android.widget.*;
import java.util.*;

  final class SourceListPageState{
    final View pageFrame;
    final LinearLayout root,primaryShell,primaryNav,pageHeaderRow,sourceCategoryStrip,sourceSelectionBar;
    final ScrollView pageScroll;
    final GridLayout sourceGrid;
    final TextView sourceHeading,sourceSelectionSummary;
    final EditText sourceFilter;
    final MainActivity.SearchDragBar searchDragBar;
    final ImageButton sourceSelectionRename;
    final Button sourceSelectionAllButton;
    final List<Models.Source> sourcePageSources,visibleSources;
    final List<String> selectedCategories;
    final Map<String,CheckBox> sourceSelectionChecks;
    final Set<String> selectedSourceUrls;
    final boolean sourceSelectionMode,primaryShellWide;
    final boolean[] sourceSelectionKinds;
    final String activeSourceCategory,query,repositoryUrl;
    final Runnable backAction,rebuildAction; final InlineSourcePage inlinePage;
    final int sourceDataRevision,densityDpi,colorSignature;
    SourceListPageState(MainActivity owner){
      inlinePage=owner.inlineSourcePage;rebuildAction=owner.sourcePageRebuildAction;selectedCategories=new ArrayList<>(owner.selectedSourceCategories);repositoryUrl=owner.sourcePageRepository;backAction=owner.systemBackAction;pageFrame=owner.pageFrame;root=owner.root;primaryShell=owner.primaryShell;primaryNav=owner.primaryNav;pageHeaderRow=owner.pageHeaderRow;pageScroll=owner.pageScroll;sourceGrid=owner.sourceGrid;sourceHeading=owner.sourceHeading;sourceFilter=owner.sourceFilter;sourceCategoryStrip=owner.sourceCategoryStrip;searchDragBar=owner.searchDragBar;sourceSelectionBar=owner.sourceSelectionBar;sourceSelectionSummary=owner.sourceSelectionSummary;sourceSelectionRename=owner.sourceSelectionRename;sourceSelectionAllButton=owner.sourceSelectionAllButton;
      sourcePageSources=owner.sourcePageSources;visibleSources=new ArrayList<>(owner.visibleSources);sourceSelectionChecks=new HashMap<>(owner.sourceSelectionChecks);selectedSourceUrls=new LinkedHashSet<>(owner.selectedSourceUrls);sourceSelectionMode=owner.sourceSelectionMode;sourceSelectionKinds=owner.sourceSelectionKinds.clone();activeSourceCategory=owner.activeSourceCategory;query=sourceFilter==null?"":sourceFilter.getText().toString();primaryShellWide=owner.primaryShellWide;sourceDataRevision=owner.sourceDataRevision;densityDpi=owner.getResources().getDisplayMetrics().densityDpi;colorSignature=owner.sourceListColorSignature();
    }
  }
