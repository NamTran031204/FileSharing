package org.example.filesharing.services;

import java.util.Collection;

public interface StoredObjectService {
    /** Goi sau khi da xoa document metadata: object khong con ai dung thi danh dau cho xoa. */
    void release(Collection<String> objectNames);

    /** Goi sau khi document metadata moi tro vao object: huy danh dau. */
    void retain(Collection<String> objectNames);
}
