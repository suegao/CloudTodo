import { useEffect, useState } from 'react';
import { HardDrive, Cloud } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { api } from '@/lib/api';
import type { StorageInfo } from '@/types/api';

/** 存储模式徽标：读取 /api/system/storage-info（LOCAL / MINIO） */
export function StorageBadge({ className }: { className?: string }) {
  const [info, setInfo] = useState<StorageInfo | null>(null);

  useEffect(() => {
    let alive = true;
    api<StorageInfo>('/api/system/storage-info')
      .then((res) => {
        if (alive) setInfo(res);
      })
      .catch(() => {
        /* 读取失败时不展示徽标，避免误导 */
      });
    return () => {
      alive = false;
    };
  }, []);

  if (!info) return null;
  const isMinio = info.storageType === 'MINIO';
  return (
    <Badge variant="outline" className={className}>
      {isMinio ? <Cloud className="h-3 w-3" /> : <HardDrive className="h-3 w-3" />}
      {isMinio ? 'MinIO 对象存储' : '本地存储'}
    </Badge>
  );
}
