import {
    CopyOutlined,
    DeleteOutlined,
    EditOutlined,
    EyeOutlined, MoreOutlined,
    PlusOutlined,
    PrinterOutlined,
    SwapOutlined,
    UndoOutlined,
} from '@ant-design/icons';
import {Button, Drawer, Dropdown, Menu, type DropdownProps, type MenuProps} from 'antd';
import { useMemo, useState } from 'react';
import { useLayoutMode } from '../../../utils/responsive.util';

export interface ActionDropdownItem<TRecord> {
  title: 'view' | 'edit' | 'remove' | string;
  titleCustom?: string;
  icon?: React.ReactNode;
  onClick?: (record?: TRecord) => void;
  permission?: string;
  hiddenIf?: (record: TRecord) => boolean;
  content?: (record?: TRecord) => React.ReactNode;
  contentLazy?: React.ComponentType<ActionDropdownLazyProps<TRecord>>;
  onSuccess?: (data: unknown) => void;
  isDanger?: boolean;
  disableIf?: (record: TRecord) => boolean;
}

export interface ActionDropdownLazyProps<TRecord> {
  title?: string;
  record?: TRecord;
  onSuccess?: (data: unknown) => void;
}

interface ActionDropdownProps<TRecord> {
  actions: ActionDropdownItem<TRecord>[];
  record?: TRecord;
  placement?: DropdownProps['placement'];
  disabled?: boolean;
  menuClassName?: string;
  onOpenChange?: (open: boolean) => void;
  canAccess?: (permission?: string) => boolean;
  trigger?: React.ReactNode;
}

const iconMap: Record<string, React.ReactNode> = {
  view: <EyeOutlined className="text-base" />,
  edit: <EditOutlined className="text-base" />,
  viewAndEdit: <EditOutlined className="text-base" />,
  copy: <CopyOutlined className="text-base text-primary" />,
  return: <UndoOutlined className="text-base text-primary" />,
  plus: <PlusOutlined className="text-base text-primary" />,
  print: <PrinterOutlined className="text-base" />,
  remove: <DeleteOutlined className="text-base" />,
  change: <SwapOutlined className="text-base" />,
};

const ActionDropdown = <TRecord,>({
  actions,
  record,
  placement = 'bottomRight',
  disabled,
  menuClassName,
  onOpenChange,
  canAccess,
  trigger,
}: ActionDropdownProps<TRecord>) => {
  const isPhone = useLayoutMode() === 'phone';
  const [sheetOpen, setSheetOpen] = useState(false);
  const accessCheck = canAccess ?? (() => true);
  const safeRecord = (record ?? {}) as TRecord;

  const menuItems = useMemo<MenuProps['items']>(() => {
    return actions
      .filter((action) => {
        if (action.hiddenIf && action.hiddenIf(safeRecord)) {
          return false;
        }

        return accessCheck(action.permission);
      })
      .map((action, index) => {
        if (action.contentLazy) {
          const ContentLazy = action.contentLazy;

          return {
            key: action.title ? `${action.title}-${index}` : `${index}`,
            label: (
              <ContentLazy
                title={action.titleCustom ?? action.title}
                record={record}
                onSuccess={action.onSuccess}
              />
            ),
          };
        }

        if (action.content) {
          return {
            key: action.title ? `${action.title}-${index}` : `${index}`,
            label: action.content(record),
            onClick: () => action.onClick?.(record),
            disabled: action.disableIf?.(safeRecord),
          };
        }

        const icon = action.icon ?? iconMap[action.title];
        const labelText = action.titleCustom ?? action.title;

        return {
          key: action.title ? `${action.title}-${index}` : `${index}`,
          label: (
            <div className="flex items-center gap-2">
              {icon}
              <span>{labelText}</span>
            </div>
          ),
          onClick: () => action.onClick?.(record),
          disabled: action.disableIf?.(safeRecord),
          danger: action.isDanger,
          className: action.isDanger ? 'text-destructive' : undefined,
        };
      });
  }, [actions, accessCheck, record, safeRecord]);

  const combinedMenuClassName = [
    'min-w-[180px] rounded-xl border border-border bg-card p-1 shadow-lg',
    '[&_.ant-dropdown-menu-item]:rounded-lg',
    '[&_.ant-dropdown-menu-item]:text-sm',
    '[&_.ant-dropdown-menu-item]:font-medium',
    '[&_.ant-dropdown-menu-item]:text-foreground',
    '[&_.ant-dropdown-menu-item:hover]:bg-muted/60',
    '[&_.ant-dropdown-menu-item-disabled]:text-muted-foreground',
    '[&_.ant-dropdown-menu-item-danger]:text-destructive',
    '[&_.ant-dropdown-menu-item-danger:hover]:bg-destructive/10',
    menuClassName,
  ]
    .filter(Boolean)
    .join(' ');

  const defaultTrigger = (
    <MoreOutlined className="text-base flex h-8 w-8 items-center justify-center rounded-lg bg-background/80 text-foreground shadow-sm hover:bg-card! pointer-coarse:h-11 pointer-coarse:w-11" />
  );

  // dien thoai: menu la sheet tu day man hinh
  if (isPhone) {
    const setOpen = (open: boolean) => {
      setSheetOpen(open);
      onOpenChange?.(open);
    };
    return (
      <>
        <span className="contents" onClick={() => !disabled && setOpen(true)}>{trigger ?? defaultTrigger}</span>
        <Drawer open={sheetOpen} onClose={() => setOpen(false)} placement="bottom" height="auto" closable={false} styles={{ body: { padding: 8 } }}>
          <Menu items={menuItems} selectable={false} onClick={() => setOpen(false)} className="border-none! [&_.ant-menu-item]:h-12! [&_.ant-menu-item]:leading-[48px]!" />
        </Drawer>
      </>
    );
  }

  return (
    <Dropdown
      menu={{ items: menuItems, className: combinedMenuClassName }}
      placement={placement}
      trigger={['click']}
      disabled={disabled}
      onOpenChange={onOpenChange}
    >
      {trigger ?? defaultTrigger}
    </Dropdown>
  );
};

export default ActionDropdown;
