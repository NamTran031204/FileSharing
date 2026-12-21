import { useSyncExternalStore } from 'react';

const query = () => window.matchMedia('(orientation: portrait)');

const subscribe = (onChange: () => void) => {
  const list = query();
  list.addEventListener('change', onChange);
  return () => list.removeEventListener('change', onChange);
};

/** true = man hinh dang doc */
export const useOrientation = (): boolean => useSyncExternalStore(subscribe, () => query().matches);
