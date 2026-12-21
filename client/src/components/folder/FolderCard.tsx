import { FolderFilled, MoreOutlined } from '@ant-design/icons';
import { Checkbox } from 'antd';
import type { MouseEvent, ReactNode } from 'react';
import ActionDropdown, { type ActionDropdownItem } from '../core/common/ActionDropdown.tsx';
import i18n from '../../i18n';
import { cardInteractions, cardStateClass, type CardItemState } from '../core/crud/cardItem';
import { DROP_ACTIVE_CLASS } from '../../utils/itemDnd';

interface FolderCardProps<TRecord = unknown> {
  name: string;
  itemCount: number;
  /** icon khoa/globe canh ten, do FolderAssetPage truyen */
  visibilityBadge?: ReactNode;
  onClick?: () => void;
  item?: CardItemState;
  actions?: ActionDropdownItem<TRecord>[];
  record?: TRecord;
  canAccess?: (permission?: string) => boolean;
}

const FolderCard = <TRecord,>({
  name,
  itemCount,
  visibilityBadge,
  onClick,
  item,
  actions,
  record,
  canAccess,
}: FolderCardProps<TRecord>) => {
  const itemLabel = itemCount === 1 ? i18n.t('core:folderCard.item') : i18n.t('core:folderCard.items');
  const cardActions: ActionDropdownItem<TRecord>[] =
    actions ??
    [
      { title: 'edit', titleCustom: i18n.t('folder:folderCard.sua') },
      { title: 'remove', titleCustom: i18n.t('folder:folderCard.xoa'), isDanger: true },
    ];
  const hasActions = cardActions.length > 0;

  const stopPropagation = (e: MouseEvent) => {
    e.stopPropagation();
  };

  return (
    <div
      {...cardInteractions(item, onClick)}
      className={`group relative flex w-full min-w-0 cursor-pointer items-center gap-4 phone:gap-2 rounded-2xl border border-border/40 bg-card p-5 phone:p-2 text-left shadow-sm transition hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-lg ${cardStateClass(item)} ${DROP_ACTIVE_CLASS}`}
    >
      {item && (
        <div
          className={`absolute left-2 top-2 transition group-hover:opacity-100 pointer-coarse:left-0 pointer-coarse:top-0 pointer-coarse:flex pointer-coarse:size-11 pointer-coarse:items-start pointer-coarse:justify-start pointer-coarse:p-1 pointer-coarse:opacity-100 ${item.selected ? '' : 'opacity-0'}`}
          onClick={stopPropagation}
          onDoubleClick={stopPropagation}
        >
          <Checkbox checked={item.selected} onChange={() => item.onSelect({ toggle: true, range: false })} />
        </div>
      )}
      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-muted text-primary transition group-hover:bg-primary group-hover:text-white">
        <FolderFilled className="text-lg" />
      </div>
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-1.5 text-sm font-semibold text-foreground transition group-hover:text-primary">
          <span className="truncate">{name}</span>
          {visibilityBadge}
        </p>
        <p className="mt-0.5 text-xs text-muted-foreground">
          {itemCount} {itemLabel}
        </p>
      </div>

      {hasActions && (
        <div
          className="opacity-0 transition group-hover:opacity-100 pointer-coarse:opacity-100"
          onClick={stopPropagation}
          onDoubleClick={stopPropagation}
        >
          <ActionDropdown<TRecord>
            actions={cardActions}
            record={record}
            canAccess={canAccess}
          />
        </div>
      )}
    </div>
  );
};

export default FolderCard;
