package com.cloudtodo.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.cloudtodo.dto.TagDto;
import com.cloudtodo.entity.Tag;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.TagRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 标签服务（跨清单的用户级标签，一个任务可挂多个标签）。
 *
 * <p>标签名在同一用户下唯一（重复创建/改名返回 409）；
 * 删除为软删除，任务侧保留 tagIds 引用，读取时按 deleted 标记过滤。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TagService {
    private static Instant toInstant(LocalDateTime v) { return v == null ? null : v.toInstant(ZoneOffset.UTC); }

    private final TagRepository tagRepository;
    private final CurrentUserService currentUserService;

    /** 当前用户的标签列表（不含已删除） */
    @Transactional(readOnly = true)
    public List<TagDto> listForCurrentUser() {
        User user = currentUserService.get();
        List<TagDto> result = tagRepository.findByUserExternalIdAndDeletedFalseOrderByUpdateTimeDesc(user.getId())
                .stream()
                .map(this::toDto)
                .toList();
        log.info("查询标签列表 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 创建标签（同名返回 409） */
    @Transactional
    public TagDto create(TagDto.TagRequest req) {
        User user = currentUserService.get();
        String name = req.name().trim();
        log.info("创建标签 userId={} name={}", user.getId(), name);
        if (tagRepository.findByUserExternalIdAndNameAndDeletedFalse(user.getId(), name).isPresent()) {
            throw new ConflictException("标签已存在: " + name);
        }
        Tag tag = tagRepository.save(Tag.builder()
                .user(user)
                .name(name)
                .deleted(false)
                .build());
        TagDto dto = toDto(tag);
        log.info("创建标签完成 id={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 重命名标签（同名返回 409） */
    @Transactional
    public TagDto rename(String id, TagDto.TagRequest req) {
        User user = currentUserService.get();
        String name = req.name().trim();
        log.info("重命名标签 userId={} tagId={} name={}", user.getId(), id, name);
        Tag tag = getOwned(id);
        tagRepository.findByUserExternalIdAndNameAndDeletedFalse(user.getId(), name)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new ConflictException("标签已存在: " + name);
                });
        tag.setName(name);
        TagDto dto = toDto(tagRepository.save(tag));
        log.info("重命名标签完成 tagId={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 删除标签（软删除；任务上的引用保留，读取时按 deleted 标记过滤） */
    @Transactional
    public void delete(String id) {
        User user = currentUserService.get();
        log.info("删除标签(软删除) userId={} tagId={}", user.getId(), id);
        Tag tag = getOwned(id);
        tag.setDeleted(true);
        tagRepository.save(tag);
        log.info("删除标签完成 tagId={} name={}", tag.getId(), tag.getName());
    }

    /** 按用户查找标签，不存在抛 404 */
    private Tag getOwned(String id) {
        User user = currentUserService.get();
        return tagRepository.findByExternalIdAndUserExternalId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("标签不存在: " + id));
    }

    /** 实体转 DTO */
    private TagDto toDto(Tag t) {
        return new TagDto(t.getId(), t.getName(), t.getDeleted(), toInstant(t.getCreateTime()), toInstant(t.getUpdateTime()));
    }
}
