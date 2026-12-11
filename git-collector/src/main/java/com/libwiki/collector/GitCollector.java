package com.libwiki.collector;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.diff.Edit;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.patch.FileHeader;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class GitCollector {

    public List<GitCommitData> collect(String repositoryPath, String repositoryName) throws Exception {

        File directory = new File(repositoryPath);

        List<GitCommitData> collectedCommits = new ArrayList<>();

        try (Git git = Git.open(directory)) {

            Iterable<RevCommit> commits = git.log().call();

            try (
                    ObjectReader reader = git.getRepository().newObjectReader();
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    DiffFormatter formatter = new DiffFormatter(output)
            ) {

                formatter.setRepository(git.getRepository());

                for (RevCommit commit : commits) {

                    List<GitFileData> files = new ArrayList<>();

                    if (commit.getParentCount() > 0) {

                        RevTree parentTree = commit.getParent(0).getTree();
                        RevTree currentTree = commit.getTree();

                        CanonicalTreeParser oldTree = new CanonicalTreeParser();
                        CanonicalTreeParser newTree = new CanonicalTreeParser();

                        oldTree.reset(reader, parentTree);
                        newTree.reset(reader, currentTree);

                        List<DiffEntry> differences =
                                formatter.scan(oldTree, newTree);

                        for (DiffEntry difference : differences) {

                            FileHeader fileHeader =
                                    formatter.toFileHeader(difference);

                            int additions = 0;
                            int deletions = 0;

                            for (Edit edit : fileHeader.toEditList()) {
                                additions += edit.getEndB() - edit.getBeginB();
                                deletions += edit.getEndA() - edit.getBeginA();
                            }

                            String path =
                                    difference.getChangeType() == DiffEntry.ChangeType.DELETE
                                            ? difference.getOldPath()
                                            : difference.getNewPath();

                            GitFileData fileData = new GitFileData(
                                    path,
                                    difference.getChangeType().name(),
                                    additions,
                                    deletions
                            );

                            files.add(fileData);
                        }
                    }

                    GitCommitData commitData = new GitCommitData(
                            commit.getName(),
                            repositoryName,
                            commit.getAuthorIdent().getName(),
                            commit.getAuthorIdent().getWhen().toInstant(),
                            commit.getFullMessage(),
                            null,
                            files
                    );

                    collectedCommits.add(commitData);
                }
            }
        }

        return collectedCommits;
    }
}