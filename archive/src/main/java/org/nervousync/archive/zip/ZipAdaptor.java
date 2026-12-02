/*
 * Licensed to the Nervousync Studio (NSYC) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.nervousync.archive.zip;

import jakarta.annotation.Nonnull;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.nervousync.archive.ArchiveEntry;
import org.nervousync.archive.ArchiveFile;
import org.nervousync.archive.adaptor.ArchiveAdaptor;
import org.nervousync.archive.core.DataFile;
import org.nervousync.archive.core.ResourceReader;
import org.nervousync.archive.core.ResourceWriter;
import org.nervousync.archive.enumerations.*;
import org.nervousync.archive.enumerations.zip.AesVendor;
import org.nervousync.archive.enumerations.zip.PasswordPurpose;
import org.nervousync.archive.enumerations.zip.StrongAccessMode;
import org.nervousync.archive.exceptions.ArchiveException;
import org.nervousync.archive.io.bzip2.BZip2InputStream;
import org.nervousync.archive.io.counting.CountingOutputStream;
import org.nervousync.archive.io.bzip2.BZip2OutputStream;
import org.nervousync.archive.io.deflate.DeflateInputStream;
import org.nervousync.archive.io.deflate.DeflateOutputStream;
import org.nervousync.archive.io.lzma.LZMAInputStream;
import org.nervousync.archive.io.lzma.LZMAOutputStream;
import org.nervousync.archive.io.xz.XZInputStream;
import org.nervousync.archive.io.xz.XZOutputStream;
import org.nervousync.archive.options.ArchiveLimit;
import org.nervousync.archive.options.ArchiveOptions;
import org.nervousync.archive.options.ExtractOptions;
import org.nervousync.archive.security.StrongKey;
import org.nervousync.archive.security.password.PasswordCredentials;
import org.nervousync.archive.security.password.PasswordProvider;
import org.nervousync.archive.security.password.PasswordRequest;
import org.nervousync.archive.zip.crypto.ZipCrypto;
import org.nervousync.archive.zip.crypto.strong.StrongInputStream;
import org.nervousync.archive.zip.io.BoundedInputStream;
import org.nervousync.archive.zip.io.ZipArchiveInputStream;
import org.nervousync.archive.zip.io.ZipArchiveOutputStream;
import org.nervousync.archive.zip.crypto.strong.StrongOutputStream;
import org.nervousync.archive.zip.models.EntryMetaData;
import org.nervousync.archive.zip.models.ExtraDataRecord;
import org.nervousync.archive.zip.models.central.CentralDirectory;
import org.nervousync.archive.zip.models.central.EndCentralDirectoryRecord;
import org.nervousync.archive.zip.models.central.Zip64EndCentralDirectory;
import org.nervousync.archive.zip.models.crypto.AesEncryptionInfo;
import org.nervousync.archive.zip.models.crypto.EncryptionInfo;
import org.nervousync.archive.zip.models.crypto.StrongEncryptionInfo;
import org.nervousync.archive.zip.models.crypto.StrongRecipientTable;
import org.nervousync.archive.zip.models.header.FileHeader;
import org.nervousync.archive.zip.models.header.GeneralFileHeader;
import org.nervousync.archive.zip.models.header.LocalFileHeader;
import org.nervousync.archive.zip.models.header.StrongDecryptionHeader;
import org.nervousync.archive.zip.resource.ZipEntryResourceReader;
import org.nervousync.archive.zip.resource.ZipEntryResourceWriter;
import org.nervousync.commons.Globals;
import org.nervousync.commons.zip.ZipGlobals;
import org.nervousync.enumerations.zip.Zip64Mode;
import org.nervousync.exceptions.builder.BuilderException;
import org.nervousync.utils.commons.*;
import org.nervousync.utils.logger.LoggerUtils;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.time.Instant;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;

/**
 * <h2 class="en-US">ZIP adaptor</h2>
 * <h2 class="zh-CN">ZIP 适配器</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
 */
public final class ZipAdaptor extends ArchiveAdaptor {

	/**
	 * <span class="en-US">Multilingual supported logger instance</span>
	 * <span class="zh-CN">多语言支持的日志对象</span>
	 */
	private static final LoggerUtils.Logger LOGGER = LoggerUtils.getLogger(ZipAdaptor.class);

	private static final int KNOWN_FLAGS = 0x0003 | 0x0100 | 0x4000;

	public static final int FIXED_SIZE = 22;
	public static final int MAX_COMMENT_LENGTH = 0xFFFF;
	public static final int MAX_SEARCH_LENGTH = MAX_COMMENT_LENGTH + FIXED_SIZE;
	private static final int LOCAL_FILE_HEADER_FIXED_SIZE = 30;
	private static final int CENTRAL_FILE_HEADER_FIXED_SIZE = 46;

	private static final Provider BC_PROVIDER = new BouncyCastleProvider();

	/**
	 * <span class="en-US">Data file</span>
	 * <span class="zh-CN">数据文件</span>
	 */
	private final DataFile dataFile;
	/**
	 * <span class="en-US">Archive options</span>
	 * <span class="zh-CN">归档选项</span>
	 */
	private final ArchiveOptions options;
	/**
	 * <span class="en-US">ZIP options</span>
	 * <span class="zh-CN">ZIP 选项</span>
	 */
	private final ZipOptions zipOptions;
	/**
	 * <span class="en-US">Current archive file input stream</span>
	 * <span class="zh-CN">当前归档文件输入流</span>
	 */
	private final ZipArchiveInputStream inputStream;
	/**
	 * <span class="en-US">Central directory</span>
	 * <span class="zh-CN">中央仓库</span>
	 */
	private CentralDirectory centralDirectory;
	/**
	 * <span class="en-US">End of central directory record</span>
	 * <span class="zh-CN">中央目录结束记录</span>
	 */
	private EndCentralDirectoryRecord endOfCentralDirectory;
	/**
	 * <span class="en-US">Zip64 end of central directory</span>
	 * <span class="zh-CN">Zip64 中央目录结束</span>
	 */
	private Zip64EndCentralDirectory zip64EndCentralDirectory = null;
	/**
	 * <span class="en-US">Strong decryption header</span>
	 * <span class="zh-CN">解密头信息</span>
	 */
	private StrongDecryptionHeader centralDecryptionHeader = null;
	/**
	 * <span class="en-US">Output temporary directory</span>
	 * <span class="zh-CN">输出临时目录</span>
	 */
	private Path tempDirectory = null;
	/**
	 * <span class="en-US">Registered entry resource writer</span>
	 * <span class="zh-CN">注册的条目写入器</span>
	 */
	private final Hashtable<String, ZipEntryResourceWriter> registerWriters = new Hashtable<>();
	/**
	 * <span class="en-US">Add or modified entry information mapping table</span>
	 * <span class="zh-CN">新增/修改条目映射表</span>
	 */
	private final Hashtable<String, LocalFileHeader> newEntries = new Hashtable<>();
	/**
	 * <span class="en-US">Drop entries path list</span>
	 * <span class="zh-CN">删除条目路径列表</span>
	 */
	private final List<String> removeEntries = new ArrayList<>();
	/**
	 * <span class="en-US">Session state</span>
	 * <span class="zh-CN">事务状态</span>
	 */
	private SessionState state = SessionState.ACTIVE;
	/**
	 * <span class="en-US">Keep workspace existed when publish failed</span>
	 * <span class="zh-CN">发布失败时保留目录</span>
	 */
	private boolean preserveWorkspace = false;

	/**
	 * <h3 class="en-US">Constructor method for the ZIP adaptor</h3>
	 * <h3 class="zh-CN">ZIP 适配器的构造方法</h3>
	 *
	 * @param dataFile   <span class="en-US">Data file</span>
	 *                   <span class="zh-CN">数据文件</span>
	 * @param options    <span class="en-US">Archive options</span>
	 *                   <span class="zh-CN">归档选项</span>
	 * @param zipOptions <span class="en-US">ZIP options</span>
	 *                   <span class="zh-CN">ZIP 选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when open archive file</span>
	 *                     <span class="zh-CN">打开归档文件出错</span>
	 */
	public ZipAdaptor(@Nonnull final DataFile dataFile, @Nonnull final ArchiveOptions options,
	                  @Nonnull final ZipOptions zipOptions) throws IOException {
		super(dataFile.filePath(), dataFile.openMode());
		this.dataFile = dataFile;
		this.options = Objects.requireNonNull(options, "options");
		this.zipOptions = Objects.requireNonNull(zipOptions, "zipOptions");
		this.inputStream = new ZipArchiveInputStream(dataFile, zipOptions);
		if (this.openMode() != OpenMode.CREATE) {
			try {
				ArchiveLimit limit = options.getArchiveLimit();
				if (limit.getMaxCompressedBytes() < this.inputStream.length()) {
					throw new ArchiveException(0x0000001A0033L, this.inputStream.length(),
							options.getArchiveLimit().getMaxCompressedBytes());
				}
				this.endOfCentralDirectory = this.readEndCentralDirectoryRecord();
				this.zip64EndCentralDirectory = this.readZip64EndCentralDirectory();
				this.centralDirectory = this.readCentralDirectory();
				if (this.centralDirectory.getFileHeaders().size() > limit.getMaxEntries()) {
					throw new ArchiveException(0x0000001A003EL, limit.getMaxEntries(),
							this.centralDirectory.getFileHeaders().size());
				}
				long totalSize = 0L;
				for (GeneralFileHeader fileHeader : this.centralDirectory.getFileHeaders()) {
					String entryPath = fileHeader.getEntryPath();
					if (StringUtils.isEmpty(entryPath)) {
						throw new ArchiveException(0x0000001A0001L);
					}

					int nameCharacters = entryPath.codePointCount(0, entryPath.length());
					if (nameCharacters > limit.getMaxNameCharacters()) {
						throw new ArchiveException(0x0000001A003EL, limit.getMaxNameCharacters(), nameCharacters);
					}

					int nestingDepth = nestingDepth(entryPath);
					if (nestingDepth > limit.getMaxNestingDepth()) {
						throw new ArchiveException(0x0000001A003EL, limit.getMaxNestingDepth(), nestingDepth);
					}

					if (fileHeader.getUncompressedSize() > limit.getMaxEntryBytes()) {
						throw new ArchiveException(0x0000001A003EL, limit.getMaxEntryBytes(),
								fileHeader.getUncompressedSize());
					}

					try {
						totalSize = Math.addExact(totalSize, fileHeader.getUncompressedSize());
					} catch (ArithmeticException e) {
						throw new ArchiveException(0x0000001A003EL, e);
					}
					if (totalSize > limit.getMaxTotalBytes()) {
						throw new ArchiveException(0x0000001A003EL, limit.getMaxTotalBytes(), totalSize);
					}

					if (fileHeader.getUncompressedSize() > 0L) {
						if (fileHeader.getCompressedSize() == 0L) {
							throw new ArchiveException(0x0000001A0011L, entryPath);
						}

						double ratio = (double) fileHeader.getUncompressedSize() / (double) fileHeader.getCompressedSize();
						if (ratio > limit.getMaxCompressionRatio()) {
							throw new ArchiveException(0x0000001A003EL, limit.getMaxCompressionRatio(), ratio);
						}
					}
				}
			} catch (IOException | RuntimeException e) {
				try {
					this.inputStream.close();
				} catch (Exception ex) {
					e.addSuppressed(ex);
				}
				throw e;
			}
		} else {
			this.centralDirectory = new CentralDirectory(zipOptions.getDuplicatePolicy());
			this.endOfCentralDirectory = new EndCentralDirectoryRecord();
			if (Zip64Mode.ALWAYS == zipOptions.getZip64Mode()) {
				this.zip64EndCentralDirectory = new Zip64EndCentralDirectory();
			}
		}
		if (this.openMode() == OpenMode.EDIT || this.openMode() == OpenMode.CREATE) {
			if (this.tempDirectory == null) {
				Path current = Path.of(dataFile.filePath()).toAbsolutePath().normalize();
				this.tempDirectory = Files.createTempDirectory(current.getParent(), ".nervousync-zip-");
			}
		}
		this.entries.clear();
		for (GeneralFileHeader fileHeader : this.centralDirectory.getFileHeaders()) {
			try {
				this.registerEntry(ArchiveEntry.describe(fileHeader, this.zipOptions.getTimeZone(), false));
			} catch (BuilderException | NullPointerException e) {
				throw new ArchiveException(0x0000001A001AL, e, this.filePath);
			}
		}
	}

	@Override
	public void merge(@Nonnull final Path target) throws IOException {
		if (this.openMode() == OpenMode.CREATE) {
			throw new ArchiveException(0x0000001A0045L);
		}
		if (!this.inputStream.splitArchive()) {
			throw new ArchiveException(0x0000001A004BL);
		}

		ZipOptions zipOptions = this.mergeOptions();
		String targetPath = target.toAbsolutePath().toString();
		Path current = target.toAbsolutePath().normalize();
		Path tempDirectory = Files.createTempDirectory(current.getParent(), ".nervousync-zip-");
		Path outputDirectory = Files.createTempDirectory(tempDirectory, "output-");
		boolean preserveRecovery = false, finished = false, dropOnFailed = !FileUtils.isExists(targetPath);

		try {
			Map<Path, Path> publishFiles;
			try (DataFile targetFile = this.dataFile.newFile(targetPath, "rw");
			     ZipArchiveOutputStream outputStream = new ZipArchiveOutputStream(outputDirectory, targetFile, zipOptions)) {
				Queue<GeneralFileHeader> headerQueue = new ArrayDeque<>();
				for (GeneralFileHeader generalFileHeader : this.centralDirectory.getFileHeaders()) {
					LocalFileHeader localFileHeader = this.readLocalFileHeader(generalFileHeader);
					GeneralFileHeader generalHeader = generalFileHeader.duplicate();
					LocalFileHeader localHeader = localFileHeader.duplicate();
					this.copyData(outputStream, generalHeader, localHeader);
					headerQueue.add(generalHeader);
				}
				this.processCentralDirectory(outputStream, headerQueue, zipOptions, false);
				outputStream.finish();
				publishFiles = outputStream.publishFiles();
			}

			List<Path> originalVolumes = new ArrayList<>();
			if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
				originalVolumes.add(target);
			}
			try {
				publishFiles(publishFiles, originalVolumes, outputDirectory.resolve("backup"));
			} catch (IOException | RuntimeException | Error e) {
				preserveRecovery = true;
				throw e;
			}
			finished = true;
		} finally {
			if (!preserveRecovery) {
				this.deleteWorkspace(tempDirectory, current.getParent());
			}
			if (!finished && dropOnFailed) {
				Files.deleteIfExists(target);
			}
		}
	}

	@Override
	public Optional<ResourceReader> openReader(final ArchiveEntry archiveEntry) throws IOException {
		Objects.requireNonNull(archiveEntry, "archiveEntry");
		GeneralFileHeader generalFileHeader = this.centralDirectory.header(archiveEntry.getEntryPath());
		if (generalFileHeader == null) {
			return Optional.empty();
		}
		if (EntryType.DIRECTORY == generalFileHeader.entryType()) {
			return Optional.empty();
		}

		return Optional.of(this.openReader(generalFileHeader));
	}

	@Override
	public Optional<ResourceWriter> openWriter(final String entryPath, final String comment) throws IOException {
		if (OpenMode.READ == this.openMode()) {
			throw new ArchiveException(0x0000001A0002L);
		}
		this.ensureActive();
		String path = this.checkedEntryPath(entryPath);
		ZipEntryResourceWriter writer = this.registerWriters.get(path);
		if (writer == null) {
			writer = new ZipEntryResourceWriter(this, this.tempDirectory, this.options,
					this.zipOptions, path, comment);
			this.registerWriters.put(path, writer);
		}
		return Optional.of(writer);
	}

	@Override
	public void addDirectory(final String rootPath, final String folderPath) throws IOException {
		for (String filePath : FileUtils.listFiles(folderPath)) {
			String itemPath = filePath.substring(folderPath.length());
			if (itemPath.startsWith(Globals.DEFAULT_PAGE_SEPARATOR)) {
				itemPath = itemPath.substring(1);
			}
			String entryPath = StringUtils.isEmpty(rootPath)
					? itemPath
					: rootPath + ZipGlobals.DEFAULT_ZIP_PAGE_SEPARATOR + itemPath;
			try (ResourceWriter writer = this.openWriter(entryPath, Globals.DEFAULT_VALUE_STRING).orElseThrow()) {
				writer.write(filePath);
				writer.finish();
			} catch (Exception e) {
				throw (e instanceof IOException) ? (IOException) e : new IOException(e);
			}
		}
	}

	/**
	 * <h3 class="en-US">Determine whether the current input stream is a multipart (split) file.</h3>
	 * <h3 class="zh-CN">判断当前输入流是分卷文件</h3>
	 *
	 * @return <span class="en-US">Determine result</span>
	 * <span class="zh-CN">判断结果</span>
	 */
	boolean splitArchive() {
		return this.inputStream.splitArchive();
	}

	/**
	 * <span class="en-US">Get the current archive file input stream</span>
	 * <span class="zh-CN">获取当前归档文件输入流</span>
	 *
	 * @return <span class="en-US">Zip archive file input stream</span>
	 * <span class="zh-CN">Zip 归档文件输入流</span>
	 * @throws IOException <span class="en-US">If an error occurs when open archive files</span>
	 *                     <span class="zh-CN">打开归档文件时出错</span>
	 */
	@Nonnull
	synchronized ZipArchiveInputStream inputStream() throws IOException {
		return this.inputStream.newStream();
	}

	/**
	 * <h3 class="en-US">Get current archive split file path list</h3>
	 * <h3 class="zh-CN">获取当前归档分卷文件列表</h3>
	 *
	 * @return <span class="en-US">Archive split file path list</span>
	 * <span class="zh-CN">归档分卷文件列表</span>
	 */
	@Nonnull
	List<Path> existVolumes() {
		return this.inputStream.existVolumes();
	}

	/**
	 * <h3 class="en-US">Read end of central directory record</h3>
	 * <h3 class="zh-CN">读取中央目录终止记录</h3>
	 *
	 * @return <span class="en-US">End of central directory record</span>
	 * <span class="zh-CN">中央目录终止记录</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read end of central directory record</span>
	 *                          <span class="zh-CN">读取中央目录终止记录时出错</span>
	 */
	@Nonnull
	EndCentralDirectoryRecord readEndCentralDirectoryRecord() throws ArchiveException {
		try {
			long currentLength = this.inputStream.length();
			if (currentLength < FIXED_SIZE) {
				throw new ArchiveException(0x000001A000BL);
			}

			int searchLength = (int) Math.min(currentLength, MAX_SEARCH_LENGTH);

			byte[] searchBuffer = this.inputStream.readLastBytes(searchLength);

			for (int offset = searchLength - FIXED_SIZE; offset >= 0; offset--) {
				if (RawUtils.readUnsignedInt(searchBuffer, offset, ByteOrder.LITTLE_ENDIAN)
						!= ZipGlobals.END_OF_CENTRAL_DIRECTORY_SIGNATURE) {
					continue;
				}

				int commentLength = RawUtils.readUnsignedShort(searchBuffer, offset + 20, ByteOrder.LITTLE_ENDIAN);

				if (offset + FIXED_SIZE + commentLength != searchLength) {
					continue;
				}

				EndCentralDirectoryRecord endCentralDirectoryRecord = new EndCentralDirectoryRecord();
				endCentralDirectoryRecord.setDiskNumber(
						RawUtils.readUnsignedShort(searchBuffer, offset + 4, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setCentralDirectoryStartDisk(
						RawUtils.readUnsignedShort(searchBuffer, offset + 6, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setEntriesOnThisDisk(
						RawUtils.readUnsignedShort(searchBuffer, offset + 8, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setTotalEntries(
						RawUtils.readUnsignedShort(searchBuffer, offset + 10, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setCentralDirectorySize(
						RawUtils.readUnsignedInt(searchBuffer, offset + 12, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setCentralDirectoryOffset(
						RawUtils.readUnsignedInt(searchBuffer, offset + 16, ByteOrder.LITTLE_ENDIAN));
				endCentralDirectoryRecord.setCommentBytes(
						Arrays.copyOfRange(searchBuffer, offset + FIXED_SIZE,
								offset + FIXED_SIZE + commentLength));
				endCentralDirectoryRecord.setDataLength(searchLength - offset);
				return endCentralDirectoryRecord;
			}
			throw new ArchiveException(0x000001A000BL);
		} catch (IOException e) {
			throw new ArchiveException(0x0000001A000AL, e);
		}
	}

	/**
	 * <h3 class="en-US">Read Zip64 end of central directory information</h3>
	 * <h3 class="zh-CN">读取 Zip64 中央目录结束信息</h3>
	 *
	 * @return <span class="en-US">Zip64 end of central directory information</span>
	 * <span class="zh-CN">Zip64 中央目录结束信息</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read Zip64 end of central directory locator</span>
	 *                          <span class="zh-CN">读取 Zip64 中央目录定位器时出错</span>
	 */
	Zip64EndCentralDirectory readZip64EndCentralDirectory() throws ArchiveException {
		if (this.endOfCentralDirectory == null) {
			return null;
		}
		try {
			long diskNumber = this.inputStream.lastDiskNumber();
			long position = this.inputStream.length(diskNumber) - this.endOfCentralDirectory.getDataLength() - 20L;
			if (position < 0L) {
				if (endOfCentralDirectory.getDiskNumber() == 0xFFFF
						|| endOfCentralDirectory.getCentralDirectoryStartDisk() == 0xFFFF
						|| endOfCentralDirectory.getEntriesOnThisDisk() == 0xFFFF
						|| endOfCentralDirectory.getTotalEntries() == 0xFFFF
						|| endOfCentralDirectory.getCentralDirectorySize() == ZipGlobals.ZIP_64_LIMIT
						|| endOfCentralDirectory.getCentralDirectoryOffset() == ZipGlobals.ZIP_64_LIMIT) {
					throw new ArchiveException(0x0000001A001FL);
				}
				//  Empty zip archive
				return null;
			}
			this.inputStream.seek(diskNumber, position);
			byte[] locatorBuffer = new byte[20];
			int readLength = this.inputStream.read(locatorBuffer);
			if (readLength != 20) {
				throw new ArchiveException(0x0000001A0011L);
			}

			if (RawUtils.readInt(locatorBuffer, 0, ByteOrder.LITTLE_ENDIAN) != ZipGlobals.ZIP64ENDCENDIRLOC) {
				return null;
			}

			Zip64EndCentralDirectory.Locator locator = new Zip64EndCentralDirectory.Locator();
			locator.setZip64EndRecordDiskNumber(RawUtils.readUnsignedInt(locatorBuffer, 4, ByteOrder.LITTLE_ENDIAN));
			locator.setZip64EndRecordOffset(RawUtils.readLong(locatorBuffer, 8, ByteOrder.LITTLE_ENDIAN));
			locator.setTotalNumberOfDisks(RawUtils.readUnsignedInt(locatorBuffer, 16, ByteOrder.LITTLE_ENDIAN));

			this.inputStream.seek(locator.getZip64EndRecordDiskNumber(), locator.getZip64EndRecordOffset());
			byte[] recordBuffer = new byte[56];
			readLength = this.inputStream.read(recordBuffer);
			if (readLength != 56) {
				throw new ArchiveException(0x0000001A0011L);
			}

			if (RawUtils.readInt(recordBuffer, 0, ByteOrder.LITTLE_ENDIAN) != ZipGlobals.ZIP64ENDCENDIRREC) {
				throw new ArchiveException(0x0000001A000CL);
			}

			Zip64EndCentralDirectory.Record record = new Zip64EndCentralDirectory.Record();
			long recordSize = RawUtils.readLong(recordBuffer, 4, ByteOrder.LITTLE_ENDIAN);
			if (recordSize < 44L) {
				throw new ArchiveException(0x0000001A000EL, "Record size");
			}

			long totalRecordSize;
			try {
				totalRecordSize = Math.addExact(12L, recordSize);
			} catch (ArithmeticException e) {
				throw new ArchiveException(0x0000001A001FL, "Record size");
			}
			validateHeaderSize(totalRecordSize, this.options.getArchiveLimit().getMaxHeaderBytes());

			long availableRecordBytes =
					this.physicalReadLimit(locator.getZip64EndRecordDiskNumber(), locator.getZip64EndRecordOffset(),
							diskNumber, position);

			if (totalRecordSize > availableRecordBytes) {
				throw new ArchiveException(0x0000001A001FL);
			}

			record.setRecordSize(recordSize);
			record.setMadeVersion(RawUtils.readUnsignedShort(recordBuffer, 12, ByteOrder.LITTLE_ENDIAN));
			record.setExtractNeeded(RawUtils.readUnsignedShort(recordBuffer, 14, ByteOrder.LITTLE_ENDIAN));
			record.setDiskNumber(RawUtils.readUnsignedInt(recordBuffer, 16, ByteOrder.LITTLE_ENDIAN));
			record.setCentralDirectoryStartDisk(RawUtils.readUnsignedInt(recordBuffer, 20, ByteOrder.LITTLE_ENDIAN));
			record.setEntriesOnThisDisk(RawUtils.readLong(recordBuffer, 24, ByteOrder.LITTLE_ENDIAN));
			record.setTotalEntries(RawUtils.readLong(recordBuffer, 32, ByteOrder.LITTLE_ENDIAN));
			record.setCentralDirectorySize(RawUtils.readLong(recordBuffer, 40, ByteOrder.LITTLE_ENDIAN));
			record.setCentralDirectoryOffset(RawUtils.readLong(recordBuffer, 48, ByteOrder.LITTLE_ENDIAN));

			if (record.getDiskNumber() < 0L
					|| record.getDiskNumber() >= locator.getTotalNumberOfDisks()
					|| record.getDiskNumber() != locator.getZip64EndRecordDiskNumber()
					|| record.getCentralDirectoryStartDisk() < 0L
					|| record.getCentralDirectoryStartDisk() >= locator.getTotalNumberOfDisks()
					|| record.getEntriesOnThisDisk() < 0L
					|| record.getTotalEntries() < record.getEntriesOnThisDisk()
					|| record.getCentralDirectorySize() < 0L
					|| record.getCentralDirectoryOffset() < 0L) {
				throw new ArchiveException(0x0000001A000EL);
			}

			long remainLength = record.getRecordSize() - 44L;
			if (remainLength > Integer.MAX_VALUE) {
				throw new ArchiveException(0x0000001A000DL);
			}
			byte[] variableData = this.inputStream.readNBytes((int) remainLength);
			if (variableData.length != (int) remainLength) {
				throw new ArchiveException(0x0000001A0011L);
			}
			Zip64EndCentralDirectory.Protection protection =
					parseProtection(record, this.endOfCentralDirectory, variableData, this.options.isStrict());

			Zip64EndCentralDirectory zip64EndCentralDirectory = new Zip64EndCentralDirectory(record, locator);
			zip64EndCentralDirectory.setProtection(protection);
			return zip64EndCentralDirectory;
		} catch (IOException e) {
			throw (e instanceof ArchiveException) ? (ArchiveException) e : new ArchiveException(0x0000001A000AL, e);
		}
	}

	/**
	 * <h3 class="en-US">Read central directory</h3>
	 * <h3 class="zh-CN">读取中央目录</h3>
	 *
	 * @return <span class="en-US">Central directory</span>
	 * <span class="zh-CN">中央目录</span>
	 * @throws IOException <span class="en-US">If an error occurs when read central directory</span>
	 *                     <span class="zh-CN">读取中央目录时出错</span>
	 */
	CentralDirectory readCentralDirectory() throws IOException {
		long diskNumber = this.endOfCentralDirectory.getCentralDirectoryStartDisk();
		long offset = this.endOfCentralDirectory.getCentralDirectoryOffset();
		long totalEntries = this.endOfCentralDirectory.getTotalEntries();
		long centralDirectorySize = this.endOfCentralDirectory.getCentralDirectorySize();
		Zip64EndCentralDirectory.Protection protection = null;
		if (this.zip64EndCentralDirectory != null) {
			Zip64EndCentralDirectory.Record zip64Record = this.zip64EndCentralDirectory.getRecord();
			diskNumber = zip64Record.getCentralDirectoryStartDisk();
			offset = zip64Record.getCentralDirectoryOffset();
			totalEntries = zip64Record.getTotalEntries();
			centralDirectorySize = zip64Record.getCentralDirectorySize();
			protection = this.zip64EndCentralDirectory.getProtection();
		}

		long maxEntries = this.options.getArchiveLimit().getMaxEntries();
		if (totalEntries < 0L) {
			throw new ArchiveException(0x0000001A001FL);
		}
		if (totalEntries > maxEntries) {
			throw new ArchiveException(0x0000001A003EL, maxEntries, totalEntries);
		}

		long headerSize = (protection == null) ? centralDirectorySize : protection.getUncompressedSize();
		validateHeaderSize(headerSize, this.options.getArchiveLimit().getMaxHeaderBytes());

		if (totalEntries > headerSize / CENTRAL_FILE_HEADER_FIXED_SIZE) {
			throw new ArchiveException(0x0000001A001CL);
		}

		if (protection == null) {
			return this.readPlainCentralDirectory(diskNumber, offset, totalEntries, centralDirectorySize);
		}
		this.inputStream.seek(diskNumber, offset);
		Zip64EndCentralDirectory.Locator locator = this.zip64EndCentralDirectory.getLocator();
		long physicalReadLimit = this.physicalReadLimit(diskNumber, offset,
				locator.getZip64EndRecordDiskNumber(), locator.getZip64EndRecordOffset());
		BoundedInputStream physicalInputStream = new BoundedInputStream(this.inputStream, physicalReadLimit);
		InputStream inputStream;

		if (!supportedCompressionMethod(protection.getCompressionMethod())) {
			throw new ArchiveException(0x0000001B004AL);
		}
		if (expectedHashLength(protection.getHashAlgorithm()) == Globals.DEFAULT_VALUE_INT) {
			throw new ArchiveException(0x0000001A001FL);
		}
		if (protection.encrypted()) {
			if (physicalReadLimit < 0L) {
				throw new IllegalArgumentException("physicalReadLimit must be non-negative");
			}

			InputStream boundedSource = new BoundedInputStream(physicalInputStream, physicalReadLimit);
			DataInputStream dataInputStream = new DataInputStream(boundedSource);

			StrongDecryptionHeader decryptionHeader =
					ZipCrypto.readStrongDecryptionHeader(dataInputStream,
							this.options.getArchiveLimit().getMaxHeaderBytes());
			this.centralDecryptionHeader = decryptionHeader;
			inputStream = StrongInputStream.centralDirectory(this.inputStream.archivePath(), physicalInputStream,
					protection, this.options.getPasswordProvider(), this.options.getCertificateProvider(),
					decryptionHeader);
		} else {
			inputStream = new BoundedInputStream(physicalInputStream, protection.getCompressedSize());
		}
		CentralDirectory centralDirectory = this.readProtectionCentralDirectory(inputStream, totalEntries, protection);

		long remaining = physicalInputStream.remaining();
		if (remaining > 0L) {
			if (remaining < Integer.BYTES + Short.BYTES) {
				throw new ArchiveException(0x0000001A001CL);
			}
			DataInputStream dataInputStream = new DataInputStream(physicalInputStream);
			byte[] signatureBuffer = new byte[Integer.BYTES + Short.BYTES];
			dataInputStream.readFully(signatureBuffer);
			if (RawUtils.readInt(signatureBuffer, 0, ByteOrder.LITTLE_ENDIAN) != ZipGlobals.DIGSIG) {
				throw new ArchiveException(0x0000001A000CL);
			}

			int signatureLength = RawUtils.readUnsignedShort(signatureBuffer, Integer.BYTES, ByteOrder.LITTLE_ENDIAN);
			if (signatureLength != remaining - signatureBuffer.length) {
				throw new ArchiveException(0x0000001A001CL);
			}
			byte[] signatureData = new byte[signatureLength];
			dataInputStream.readFully(signatureData);
			centralDirectory.setSignatureData(signatureData);
		}

		return centralDirectory;
	}

	/**
	 * <h3 class="en-US">Read local file header information</h3>
	 * <h3 class="zh-CN">读取本地文件头信息</h3>
	 *
	 * @param generalFileHeader <span class="en-US">General file header</span>
	 *                          <span class="zh-CN">中央目录头</span>
	 * @return <span class="en-US">Local file header information</span>
	 * <span class="zh-CN">本地文件头信息</span>
	 * @throws IOException <span class="en-US">If an error occurs when read data or data invalid</span>
	 *                     <span class="zh-CN">读取错误或数据异常</span>
	 */
	@Nonnull
	synchronized LocalFileHeader readLocalFileHeader(@Nonnull final GeneralFileHeader generalFileHeader)
			throws IOException {
		return readLocalFileHeader(this.inputStream, generalFileHeader, this.options);
	}

	/**
	 * <h3 class="en-US">Static method for read local file header information</h3>
	 * <h3 class="zh-CN">静态方法用于读取本地文件头信息</h3>
	 *
	 * @param inputStream       <span class="en-US">Archive file input stream</span>
	 *                          <span class="zh-CN">归档文件输入流</span>
	 * @param generalFileHeader <span class="en-US">General file header</span>
	 *                          <span class="zh-CN">中央目录头</span>
	 * @param options           <span class="en-US">Archive options</span>
	 *                          <span class="zh-CN">归档选项</span>
	 * @return <span class="en-US">Local file header information</span>
	 * <span class="zh-CN">本地文件头信息</span>
	 * @throws IOException <span class="en-US">If an error occurs when read data or data invalid</span>
	 *                     <span class="zh-CN">读取错误或数据异常</span>
	 */
	@Nonnull
	static LocalFileHeader readLocalFileHeader(@Nonnull final ZipArchiveInputStream inputStream,
	                                           @Nonnull final GeneralFileHeader generalFileHeader,
	                                           @Nonnull final ArchiveOptions options) throws IOException {
		Objects.requireNonNull(inputStream, "inputStream");
		Objects.requireNonNull(generalFileHeader, "generalFileHeader");
		Objects.requireNonNull(options, "options");

		long diskNumber = generalFileHeader.getDiskNumberStart();
		long localHeaderOffset = generalFileHeader.getOffsetLocalHeader();

		if (diskNumber < 0L || localHeaderOffset < 0L) {
			throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
		}

		long diskLength = inputStream.length(diskNumber);
		if (localHeaderOffset > diskLength || (diskLength - localHeaderOffset) < LOCAL_FILE_HEADER_FIXED_SIZE) {
			throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
		}

		inputStream.seek(diskNumber, localHeaderOffset);
		DataInputStream dataInputStream = new DataInputStream(inputStream);

		byte[] fixedHeader = new byte[LOCAL_FILE_HEADER_FIXED_SIZE];
		dataInputStream.readFully(fixedHeader);

		int signature = RawUtils.readInt(fixedHeader, 0, ByteOrder.LITTLE_ENDIAN);

		if (Integer.toUnsignedLong(signature) != ZipGlobals.LOCSIG) {
			throw new ArchiveException(0x0000001A000CL, generalFileHeader.getEntryPath());
		}

		LocalFileHeader fileHeader = new LocalFileHeader();

		fileHeader.setSignature(signature);
		fileHeader.setDiskNumberStart(diskNumber);
		fileHeader.setOffsetLocalHeader(localHeaderOffset);

		fileHeader.setExtractNeeded(RawUtils.readUnsignedShort(fixedHeader, 4, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setGeneralPurpose(RawUtils.readUnsignedShort(fixedHeader, 6, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setCompressionMethod(RawUtils.readUnsignedShort(fixedHeader, 8, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setLastModifiedTime(RawUtils.readUnsignedShort(fixedHeader, 10, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setLastModifiedDate(RawUtils.readUnsignedShort(fixedHeader, 12, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setCrc32(RawUtils.readUnsignedInt(fixedHeader, 14, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setCompressedSize(RawUtils.readUnsignedInt(fixedHeader, 18, ByteOrder.LITTLE_ENDIAN));
		fileHeader.setUncompressedSize(RawUtils.readUnsignedInt(fixedHeader, 22, ByteOrder.LITTLE_ENDIAN));

		fileHeader.setExternalFileAttr(generalFileHeader.getExternalFileAttr());
		fileHeader.setMadeVersion(generalFileHeader.getMadeVersion());

		int nameLength = RawUtils.readUnsignedShort(fixedHeader, 26, ByteOrder.LITTLE_ENDIAN);
		int extraFieldLength = RawUtils.readUnsignedShort(fixedHeader, 28, ByteOrder.LITTLE_ENDIAN);

		long localHeaderSize = Math.addExact(LOCAL_FILE_HEADER_FIXED_SIZE, Math.addExact(nameLength, (long) extraFieldLength));
		validateHeaderSize(localHeaderSize, options.getArchiveLimit().getMaxHeaderBytes());
		if (localHeaderSize > (diskLength - localHeaderOffset)) {
			throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
		}

		fileHeader.setNameLength(nameLength);
		fileHeader.setExtraFieldLength(extraFieldLength);

		if (nameLength > 0) {
			byte[] nameBytes = new byte[nameLength];
			dataInputStream.readFully(nameBytes);
			String entryPath = new String(nameBytes, fileHeader.utf8Encoded() ? StandardCharsets.UTF_8 : options.getCharset());
			if (options.isStrict()) {
				validateEntryPath(entryPath);
			}
			fileHeader.setEntryPath(entryPath);
		} else {
			fileHeader.setEntryPath(null);
		}

		byte[] extraFieldBytes = new byte[extraFieldLength];
		if (extraFieldLength > 0) {
			dataInputStream.readFully(extraFieldBytes);
			fileHeader.setExtraDataRecords(readExtraDataRecords(extraFieldBytes));
		} else {
			fileHeader.setExtraDataRecords(Collections.emptyList());
		}

		readLocalZip64ExtendedInformation(fileHeader, generalFileHeader.getCompressedSize(),
				generalFileHeader.getUncompressedSize(), options.isStrict());
		readAesEncryptionInformation(fileHeader);
		if (fileHeader.encryptionMethod() == ZipGlobals.ENC_METHOD_STRONG) {
			if (generalFileHeader.getEncryptionInfo() == null) {
				throw new ArchiveException(0x0000001A0027L, generalFileHeader.getEntryPath());
			}
			fileHeader.setEncryptionInfo(generalFileHeader.getEncryptionInfo());
		}

		boolean masked = (fileHeader.getGeneralPurpose() & 0x2000) != 0;

		boolean deferredValues = fileHeader.hasDataDescriptor() || masked;

		if (options.isStrict()) {
			boolean zip64VersionUpgrade =
					generalFileHeader.getExtractNeeded() == ZipGlobals.ZIP_64_VERSION
							&& fileHeader.getExtractNeeded() < ZipGlobals.ZIP_64_VERSION
							&& hasZip64ExtraData(generalFileHeader);

			if ((!zip64VersionUpgrade
					&& fileHeader.getExtractNeeded() != generalFileHeader.getExtractNeeded())
					|| fileHeader.getGeneralPurpose() != generalFileHeader.getGeneralPurpose()
					|| fileHeader.getCompressionMethod() != generalFileHeader.getCompressionMethod()) {
				throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
			}

			if (!masked) {
				if (!Objects.equals(fileHeader.getEntryPath(), generalFileHeader.getEntryPath())
						|| fileHeader.getLastModifiedTime() != generalFileHeader.getLastModifiedTime()
						|| fileHeader.getLastModifiedDate() != generalFileHeader.getLastModifiedDate()) {
					throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
				}
			}

			if (!deferredValues) {
				if (fileHeader.getCrc32() != generalFileHeader.getCrc32()
						|| fileHeader.getCompressedSize() != generalFileHeader.getCompressedSize()
						|| fileHeader.getUncompressedSize() != generalFileHeader.getUncompressedSize()) {
					throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
				}
			}

			if (fileHeader.getEncryptionInfo() == null) {
				if (generalFileHeader.getEncryptionInfo() != null) {
					throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
				}
			} else {
				if (!fileHeader.getEncryptionInfo().equals(generalFileHeader.getEncryptionInfo())) {
					throw new ArchiveException(0x0000001A001FL, generalFileHeader.getEntryPath());
				}
			}
		}

		fileHeader.setCrc32(generalFileHeader.getCrc32());
		fileHeader.setCompressedSize(generalFileHeader.getCompressedSize());
		fileHeader.setUncompressedSize(generalFileHeader.getUncompressedSize());

		try {
			fileHeader.setOffsetStartOfData(Math.addExact(localHeaderOffset, localHeaderSize));
		} catch (ArithmeticException e) {
			throw new ArchiveException(0x0000001A001FL, e, generalFileHeader.getEntryPath());
		}

		return fileHeader;
	}

	/**
	 * <h3 class="en-US">Static method for parse Zip64 end central directory protection information</h3>
	 * <h3 class="zh-CN">静态方法用于解析 Zip64 中央目录保护定义</h3>
	 *
	 * @param record       <span class="en-US">Zip64 end of central directory record</span>
	 *                     <span class="zh-CN">Zip64 中央目录结束记录定义</span>
	 * @param endRecord    <span class="en-US">End of central directory record</span>
	 *                     <span class="zh-CN">中央目录结束记录定义</span>
	 * @param variableData <span class="en-US">Will parsed data bytes</span>
	 *                     <span class="zh-CN">要解析的数据</span>
	 * @param strict       <span class="en-US">Strict flag</span>
	 *                     <span class="zh-CN">严格标记</span>
	 * @return <span class="en-US">Zip64 end central directory protection information</span>
	 * <span class="zh-CN">Zip64 中央目录保护定义</span>
	 * @throws IOException <span class="en-US">Data invalid</span>
	 *                     <span class="zh-CN">数据错误</span>
	 */
	static Zip64EndCentralDirectory.Protection parseProtection(@Nonnull final Zip64EndCentralDirectory.Record record,
	                                                           @Nonnull final EndCentralDirectoryRecord endRecord,
	                                                           final byte[] variableData, final boolean strict)
			throws IOException {
		if (variableData.length < 28) {
			record.setExtensibleDataSector(Arrays.copyOf(variableData, variableData.length));
			return null;
		}
		int compressionMethod = RawUtils.readUnsignedShort(variableData, 0, ByteOrder.LITTLE_ENDIAN);
		long compressedSize = RawUtils.readLong(variableData, 2, ByteOrder.LITTLE_ENDIAN);
		long uncompressedSize = RawUtils.readLong(variableData, 10, ByteOrder.LITTLE_ENDIAN);
		int algorithm = RawUtils.readUnsignedShort(variableData, 18, ByteOrder.LITTLE_ENDIAN);
		int bitLength = RawUtils.readUnsignedShort(variableData, 20, ByteOrder.LITTLE_ENDIAN);
		int flags = RawUtils.readUnsignedShort(variableData, 22, ByteOrder.LITTLE_ENDIAN);
		int hashAlgorithm = RawUtils.readUnsignedShort(variableData, 24, ByteOrder.LITTLE_ENDIAN);
		int hashLength = RawUtils.readUnsignedShort(variableData, 26, ByteOrder.LITTLE_ENDIAN);

		boolean transformedCentralDirectory =
				compressionMethod != ZipGlobals.COMP_STORE
						|| algorithm != ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_NONE;
		boolean hashedCentralDirectory =
				hashAlgorithm != ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE || hashLength > 0;

		boolean hashLengthWithinRecord = hashLength <= variableData.length - 28;

		boolean validateStructure =
				hashLengthWithinRecord
						&& compressedSize >= 0L
						&& uncompressedSize >= 0L
						&& recognizedCompressionMethod(compressionMethod)
						&& validateEncryptionParameters(algorithm, bitLength, flags)
						&& hashLength == expectedHashLength(hashAlgorithm);

		if (((record.getExtractNeeded() & 0xFF) >= 62)
				&& validateStructure && (transformedCentralDirectory || hashedCentralDirectory)) {
			boolean directoryMarkers =
					endRecord.getTotalEntries() == 0xFFFF
							&& endRecord.getEntriesOnThisDisk() == 0
							&& record.getEntriesOnThisDisk() == 0;
			if (transformedCentralDirectory && !directoryMarkers) {
				if (strict) {
					throw new ArchiveException(0x0000001A001EL);
				} else {
					LOGGER.warn("Zip64_End_Central_Directory_Protection_Structure_Invalid");
				}
			}
			int hashEnd = 28 + hashLength;

			//  V2 Protection
			Zip64EndCentralDirectory.Protection protection = new Zip64EndCentralDirectory.Protection();

			protection.setCompressionMethod(compressionMethod);
			protection.setCompressedSize(compressedSize);
			protection.setUncompressedSize(uncompressedSize);
			protection.setAlgorithm(algorithm);
			protection.setKeyBitLength(bitLength);
			protection.setFlags(flags);
			protection.setHashAlgorithm(hashAlgorithm);
			protection.setHashData(Arrays.copyOfRange(variableData, 28, hashEnd));

			record.setExtensibleDataSector(Arrays.copyOfRange(variableData, hashEnd, variableData.length));

			return protection;
		}
		record.setExtensibleDataSector(Arrays.copyOf(variableData, variableData.length));
		return null;
	}

	/**
	 * <h3 class="en-US">Validate header size</h3>
	 * <h3 class="zh-CN">验证头大小</h3>
	 *
	 * @param headerSize     <span class="en-US">Header size</span>
	 *                       <span class="zh-CN">头大小</span>
	 * @param maxHeaderBytes <span class="en-US">Allowed maximum size</span>
	 *                       <span class="zh-CN">允许的最大值</span>
	 * @throws IOException <span class="en-US">Validation failed</span>
	 *                     <span class="zh-CN">验证失败</span>
	 */
	private static void validateHeaderSize(final long headerSize, final long maxHeaderBytes) throws IOException {
		if (headerSize < 0L) {
			throw new ArchiveException(0x0000001A001FL);
		}
		if (maxHeaderBytes <= 0L) {
			throw new IllegalArgumentException("maxHeaderBytes must be positive");
		}
		if (headerSize > maxHeaderBytes) {
			throw new ArchiveException(0x0000001A003EL, maxHeaderBytes, headerSize);
		}
	}

	/**
	 * <h3 class="en-US">Check weather the file header contains zip64 information</h3>
	 * <h3 class="zh-CN">检查文件头是否包含 Zip64 信息</h3>
	 *
	 * @param fileHeader <span class="en-US">File header</span>
	 *                   <span class="zh-CN">文件头</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 */
	private static boolean hasZip64ExtraData(final FileHeader fileHeader) {
		return Optional.ofNullable(fileHeader.getExtraDataRecords())
				.map(records ->
						records.stream().anyMatch(record ->
								record.getHeaderId() == ZipGlobals.ZIP64_EXTRA_HEADER_ID))
				.orElse(false);
	}

	/**
	 * <h3 class="en-US">Get the physical read limit</h3>
	 * <h3 class="zh-CN">获取读取的物理边界</h3>
	 *
	 * @param startDisk   <span class="en-US">Start disk number</span>
	 *                    <span class="zh-CN">起始磁盘编号</span>
	 * @param startOffset <span class="en-US">Start offset</span>
	 *                    <span class="zh-CN">起始偏移值</span>
	 * @param endDisk     <span class="en-US">End disk number</span>
	 *                    <span class="zh-CN">终止磁盘编号</span>
	 * @param endOffset   <span class="en-US">End offset</span>
	 *                    <span class="zh-CN">终止偏移值</span>
	 * @return <span class="en-US">The physical read limit</span>
	 * <span class="zh-CN">读取的物理边界</span>
	 * @throws IOException <span class="en-US">If the disk number invalid or offset invalid</span>
	 *                     <span class="zh-CN">磁盘编号错误或偏移值错误</span>
	 */
	private long physicalReadLimit(final long startDisk, final long startOffset,
	                               final long endDisk, final long endOffset) throws IOException {
		if (startDisk < 0L || endDisk < startDisk || endDisk > this.inputStream.lastDiskNumber()) {
			throw new ArchiveException(0x0000001A001FL);
		}

		long startDiskLength = this.inputStream.length(startDisk);
		long endDiskLength = this.inputStream.length(endDisk);
		if (startOffset < 0L || startOffset > startDiskLength || endOffset < 0L || endOffset > endDiskLength) {
			throw new ArchiveException(0x0000001A001FL);
		}
		if (startDisk == endDisk) {
			if (endOffset < startOffset) {
				throw new ArchiveException(0x0000001A001FL);
			}
			return endOffset - startOffset;
		}

		try {
			long readLimit = startDiskLength - startOffset;
			for (long diskNumber = startDisk + 1L; diskNumber < endDisk; diskNumber++) {
				readLimit = Math.addExact(readLimit, this.inputStream.length(diskNumber));
			}
			return Math.addExact(readLimit, endOffset);
		} catch (ArithmeticException e) {
			throw new ArchiveException(0x0000001A001FL, e);
		}
	}

	/**
	 * <h3 class="en-US">Static method for read extra data records</h3>
	 * <h3 class="zh-CN">静态方法用于读取扩展数据记录列表</h3>
	 *
	 * @param extraFieldBuffer <span class="en-US">Extra information data bytes</span>
	 *                         <span class="zh-CN">扩展信息数据</span>
	 * @return <span class="en-US">Extra data record list</span>
	 * <span class="zh-CN">扩展数据记录列表</span>
	 */
	private static List<ExtraDataRecord> readExtraDataRecords(final byte[] extraFieldBuffer) throws IOException {
		int position = 0;
		List<ExtraDataRecord> extraDataRecords = new ArrayList<>();
		while (position < extraFieldBuffer.length) {
			if ((extraFieldBuffer.length - position) < 4) {
				throw new ArchiveException(0x0000001A001DL);
			}
			int headerId = RawUtils.readUnsignedShort(extraFieldBuffer, position, ByteOrder.LITTLE_ENDIAN);
			position += Short.BYTES;
			int dataSize = RawUtils.readUnsignedShort(extraFieldBuffer, position, ByteOrder.LITTLE_ENDIAN);
			position += Short.BYTES;
			if ((extraFieldBuffer.length - position) < dataSize) {
				throw new ArchiveException(0x0000001A001DL);
			}
			byte[] dataBytes = new byte[dataSize];
			if (dataSize > 0) {
				System.arraycopy(extraFieldBuffer, position, dataBytes, 0, dataSize);
				position += dataSize;
			}
			extraDataRecords.add(new ExtraDataRecord(headerId, dataBytes));
		}
		return extraDataRecords.isEmpty() ? null : extraDataRecords;
	}

	/**
	 * <h3 class="en-US">Static method for read local Zip64 extended information</h3>
	 * <h3 class="zh-CN">静态方法用于读取本地 Zip64 扩展信息</h3>
	 *
	 * @param fileHeader       <span class="en-US">File header instance object</span>
	 *                         <span class="zh-CN">文件头实例对象</span>
	 * @param compressedSize   <span class="en-US">Compressed data size</span>
	 *                         <span class="zh-CN">压缩后数据大小</span>
	 * @param uncompressedSize <span class="en-US">Uncompressed data size</span>
	 *                         <span class="zh-CN">未压缩数据大小</span>
	 * @param strict           <span class="en-US">Strict format flag</span>
	 *                         <span class="zh-CN">严格格式标记</span>
	 * @throws IOException <span class="en-US">If an error occurs when read Zip64 extended information</span>
	 *                     <span class="zh-CN">读取 Zip64 扩展信息时出错</span>
	 */
	private static void readLocalZip64ExtendedInformation(final LocalFileHeader fileHeader,
	                                                      final long compressedSize, final long uncompressedSize,
	                                                      final boolean strict) throws IOException {
		ExtraDataRecord zip64Record = null;

		List<ExtraDataRecord> records = fileHeader.getExtraDataRecords();

		if (records != null) {
			for (ExtraDataRecord record : records) {
				if (record.getHeaderId() != ZipGlobals.ZIP64_EXTRA_HEADER_ID) {
					continue;
				}
				if (zip64Record != null) {
					// Duplicate zip64 header found
					throw new ArchiveException(0x0000001A0013L);
				}
				zip64Record = record;
			}
		}

		boolean compressedSizePlaceholder = fileHeader.getCompressedSize() == ZipGlobals.ZIP_64_LIMIT;
		boolean uncompressedSizePlaceholder = fileHeader.getUncompressedSize() == ZipGlobals.ZIP_64_LIMIT;

		boolean localUsesZip64 = compressedSizePlaceholder || uncompressedSizePlaceholder;

		boolean deferredValues = fileHeader.hasDataDescriptor() || (fileHeader.getGeneralPurpose() & 0x2000) != 0;

		if (zip64Record == null) {
			if (localUsesZip64) {
				throw new ArchiveException(0x0000001A0012L);
			}
			return;
		}

		if (strict) {
			if (!deferredValues && (!compressedSizePlaceholder || !uncompressedSizePlaceholder)) {
				throw new ArchiveException(0x0000001A001FL);
			}

			if (localUsesZip64 && compressedSizePlaceholder != uncompressedSizePlaceholder) {
				throw new ArchiveException(0x0000001A001FL);
			}
		}
		byte[] dataBytes = zip64Record.getDataBytes();

		if (dataBytes.length < Long.BYTES * 2) {
			throw new ArchiveException(0x0000001A001DL);
		}

		if (strict && dataBytes.length != Long.BYTES * 2) {
			throw new ArchiveException(0x0000001A001DL);
		}

		ByteBuffer buffer = ByteBuffer.wrap(dataBytes).order(ByteOrder.LITTLE_ENDIAN);

		long zip64UncompressedSize = buffer.getLong();
		long zip64CompressedSize = buffer.getLong();

		if (deferredValues) {
			if (((zip64UncompressedSize != 0L && zip64UncompressedSize != uncompressedSize)
					|| (zip64CompressedSize != 0L && zip64CompressedSize != compressedSize))
					&& strict) {
				throw new ArchiveException(0x0000001A001FL);
			}
			return;
		}

		fileHeader.setUncompressedSize(zip64UncompressedSize);
		fileHeader.setCompressedSize(zip64CompressedSize);
	}

	/**
	 * <h3 class="en-US">Static method for read Zip64 extended information</h3>
	 * <h3 class="zh-CN">静态方法用于读取 Zip64 扩展信息</h3>
	 *
	 * @param fileHeader <span class="en-US">File header instance object</span>
	 *                   <span class="zh-CN">文件头实例对象</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read Zip64 extended information</span>
	 *                          <span class="zh-CN">读取 Zip64 扩展信息时出错</span>
	 */
	private static void readGeneralZip64ExtendedInformation(final GeneralFileHeader fileHeader)
			throws ArchiveException {
		if (fileHeader == null) {
			throw new ArchiveException(0x0000001A0010L);
		}

		if (fileHeader.getExtraDataRecords() != null && !fileHeader.getExtraDataRecords().isEmpty()) {
			boolean processed = false;
			for (ExtraDataRecord extraDataRecord : fileHeader.getExtraDataRecords()) {
				if (extraDataRecord.getHeaderId() == ZipGlobals.ZIP64_EXTRA_HEADER_ID) {
					if (extraDataRecord.getDataBytes() == null || extraDataRecord.getDataBytes().length == 0) {
						if (fileHeader.getUncompressedSize() == ZipGlobals.ZIP_64_LIMIT
								|| fileHeader.getCompressedSize() == ZipGlobals.ZIP_64_LIMIT
								|| fileHeader.getOffsetLocalHeader() == ZipGlobals.ZIP_64_LIMIT
								|| fileHeader.getDiskNumberStart() == 0xFFFFL) {
							throw new ArchiveException(0x0000001A0012L);
						}
						processed = true;
						continue;
					}
					if (processed) {
						throw new ArchiveException(0x0000001A0013L);
					}
					byte[] dataBytes = extraDataRecord.getDataBytes();
					int position = 0;
					long uncompressedSize = readZip64Value(dataBytes, position, fileHeader.getUncompressedSize());
					if (uncompressedSize != Globals.DEFAULT_VALUE_LONG) {
						position += Long.BYTES;
					}
					long compressedSize = readZip64Value(dataBytes, position, fileHeader.getCompressedSize());
					if (compressedSize != Globals.DEFAULT_VALUE_LONG) {
						position += Long.BYTES;
					}
					long localHeaderOffset = readZip64Value(dataBytes, position, fileHeader.getOffsetLocalHeader());
					if (localHeaderOffset != Globals.DEFAULT_VALUE_LONG) {
						position += Long.BYTES;
					}
					if (uncompressedSize != Globals.DEFAULT_VALUE_LONG) {
						fileHeader.setUncompressedSize(uncompressedSize);
					}
					if (compressedSize != Globals.DEFAULT_VALUE_LONG) {
						fileHeader.setCompressedSize(compressedSize);
					}
					if (localHeaderOffset != Globals.DEFAULT_VALUE_LONG) {
						fileHeader.setOffsetLocalHeader(localHeaderOffset);
					}
					if (fileHeader.getDiskNumberStart() == 0xFFFFL) {
						if ((position + Integer.BYTES) > dataBytes.length) {
							throw new ArchiveException(0x0000001A001DL);
						}
						fileHeader.setDiskNumberStart(
								RawUtils.readUnsignedInt(dataBytes, position, ByteOrder.LITTLE_ENDIAN));
					}
					processed = true;
				}
			}
		}
	}

	/**
	 * <h3 class="en-US">Static method for read data value</h3>
	 * <h3 class="zh-CN">静态方法用于读取数据</h3>
	 *
	 * @param dataBytes    <span class="en-US">Binary data array</span>
	 *                     <span class="zh-CN">二进制数据</span>
	 * @param position     <span class="en-US">Data position</span>
	 *                     <span class="zh-CN">数据所在位置</span>
	 * @param currentValue <span class="en-US">Current data value</span>
	 *                     <span class="zh-CN">当前数据</span>
	 * @return <span class="en-US">Read data value, return -1 if data not existed</span>
	 * <span class="zh-CN">读取的数据，数据不存在返回 -1</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read data</span>
	 *                          <span class="zh-CN">读取数据时出错</span>
	 */
	private static long readZip64Value(final byte[] dataBytes, final int position, final long currentValue)
			throws ArchiveException {
		if (currentValue == ZipGlobals.ZIP_64_LIMIT) {
			if ((position + Long.BYTES) > dataBytes.length) {
				throw new ArchiveException(0x0000001A001DL);
			}
			long readValue = RawUtils.readLong(dataBytes, position, ByteOrder.LITTLE_ENDIAN);
			if (readValue < 0L) {
				throw new ArchiveException(0x0000001A0011L, readValue);
			}
			return readValue;
		}
		return Globals.DEFAULT_VALUE_LONG;
	}

	private static void check(final boolean processed, final ExtraDataRecord record, final FileHeader fileHeader)
			throws ArchiveException {
		if (processed) {
			throw new ArchiveException(0x0000001A0018L);
		}
		if (record.getDataBytes() == null || record.getDataBytes().length == 0) {
			throw new ArchiveException(0x0000001A0012L);
		}
		if (!fileHeader.encrypted()) {
			throw new ArchiveException(0x0000001A0019L);
		}
	}

	/**
	 * <h3 class="en-US">Static method for read AES encryption information</h3>
	 * <h3 class="zh-CN">静态方法用于读取 AES 加密信息</h3>
	 *
	 * @param fileHeader <span class="en-US">File header instance object</span>
	 *                   <span class="zh-CN">文件头实例对象</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read AES encryption information</span>
	 *                          <span class="zh-CN">读取 AES 加密信息时出错</span>
	 */
	private static void readAesEncryptionInformation(final FileHeader fileHeader) throws ArchiveException {
		if (fileHeader == null) {
			throw new ArchiveException(0x0000001A0010L);
		}
		int declaredCompressionMethod = fileHeader.getCompressionMethod();
		boolean processed = false;

		if (fileHeader.getExtraDataRecords() != null && !fileHeader.getExtraDataRecords().isEmpty()) {
			for (ExtraDataRecord record : fileHeader.getExtraDataRecords()) {
				if (record.getHeaderId() == ZipGlobals.AES_ENC_HEADER_ID) {
					check(processed, record, fileHeader);
					if (declaredCompressionMethod != ZipGlobals.COMP_AES) {
						throw new ArchiveException(0x0000001A0021L, declaredCompressionMethod);
					}
					byte[] dataBytes = record.getDataBytes();
					if (dataBytes.length != 7) {
						throw new ArchiveException(0x0000001A0015L);
					}
					int version = RawUtils.readUnsignedShort(dataBytes, 0, ByteOrder.LITTLE_ENDIAN);
					AesVendor aesVendor;
					switch (version) {
						case 1:
							aesVendor = AesVendor.AE_1;
							break;
						case 2:
							aesVendor = AesVendor.AE_2;
							break;
						default:
							throw new ArchiveException(0x0000001A0016L, version);
					}
					if (dataBytes[2] != 'A' || dataBytes[3] != 'E') {
						throw new ArchiveException(0x0000001A0017L, new String(dataBytes, 2, 2));
					}
					int strength = dataBytes[4] & 0xFF;
					int compressionMethod = RawUtils.readUnsignedShort(dataBytes, 5, ByteOrder.LITTLE_ENDIAN);

					if (compressionMethod == ZipGlobals.COMP_AES || !recognizedCompressionMethod(compressionMethod)) {
						throw new ArchiveException(0x0000001A0021L, compressionMethod);
					}

					fileHeader.setEncryptionInfo(new AesEncryptionInfo(aesVendor, strength));
					fileHeader.setCompressionMethod(compressionMethod);

					processed = true;
				}
			}
		}
		if (declaredCompressionMethod == ZipGlobals.COMP_AES && !processed) {
			throw new ArchiveException(0x0000001A0022L);
		}
	}

	/**
	 * <h3 class="en-US">Static method for read strong encryption information</h3>
	 * <h3 class="zh-CN">静态方法用于读取增强加密信息</h3>
	 *
	 * @param fileHeader <span class="en-US">File header instance object</span>
	 *                   <span class="zh-CN">文件头实例对象</span>
	 * @throws ArchiveException <span class="en-US">If an error occurs when read AES encryption information</span>
	 *                          <span class="zh-CN">读取 AES 加密信息时出错</span>
	 */
	private static void readStrongEncryptionInformation(final FileHeader fileHeader) throws ArchiveException {
		if (fileHeader == null) {
			throw new ArchiveException(0x0000001A0010L);
		}
		boolean processed = false;

		if (fileHeader.getExtraDataRecords() != null && !fileHeader.getExtraDataRecords().isEmpty()) {
			for (ExtraDataRecord record : fileHeader.getExtraDataRecords()) {
				if (record.getHeaderId() == ZipGlobals.STRONG_ENC_HEADER_ID) {
					check(processed, record, fileHeader);
					if (fileHeader.encryptionMethod() != ZipGlobals.ENC_METHOD_STRONG) {
						throw new ArchiveException(0x0000001A0025L, fileHeader.encryptionMethod());
					}
					byte[] dataBytes = record.getDataBytes();
					if (dataBytes == null || dataBytes.length < 8) {
						throw new ArchiveException(0x0000001A0015L);
					}

					int format = RawUtils.readUnsignedShort(dataBytes, 0, ByteOrder.LITTLE_ENDIAN);
					if (format != 2) {
						throw new ArchiveException(0x0000001A0026L, format);
					}

					int algorithm = RawUtils.readUnsignedShort(dataBytes, 2, ByteOrder.LITTLE_ENDIAN);
					int keyBitLength = RawUtils.readUnsignedShort(dataBytes, 4, ByteOrder.LITTLE_ENDIAN);
					int flags = RawUtils.readUnsignedShort(dataBytes, 6, ByteOrder.LITTLE_ENDIAN);
					if (!validateEncryptionFlags(flags)) {
						throw new ArchiveException(0x0000001A0015L);
					}

					byte[] certificateData = Arrays.copyOfRange(dataBytes, 8, dataBytes.length);

					StrongAccessMode accessMode = StrongAccessMode.from(flags);
					if (accessMode.useCertificate()) {
						try {
							StrongRecipientTable.readCentral(certificateData, ZipGlobals.MAX_RECIPIENTS);
						} catch (IOException e) {
							throw new ArchiveException(0x0000001A0015L, e);
						}
					} else if (certificateData.length != 0) {
						throw new ArchiveException(0x0000001A0015L);
					}

					fileHeader.setEncryptionInfo(new StrongEncryptionInfo(algorithm, keyBitLength, flags, certificateData));

					processed = true;
				}
			}
		}
		if (!processed) {
			throw new ArchiveException(0x0000001A0022L);
		}
	}

	/**
	 * <h3 class="en-US">Static method for check the given compression method was recognized</h3>
	 * <h3 class="zh-CN">静态方法用于检查给定的压缩方式代码是否合法</h3>
	 *
	 * @param compressionMethod <span class="en-US">Compression method</span>
	 *                          <span class="zh-CN">压缩方式代码</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 */
	private static boolean recognizedCompressionMethod(final int compressionMethod) {
		return (compressionMethod >= 0 && compressionMethod <= 10 && compressionMethod != 7)
				|| compressionMethod == 12 || compressionMethod == 14 || compressionMethod == 16
				|| (compressionMethod >= 18 && compressionMethod <= 20)
				|| (compressionMethod >= 93 && compressionMethod <= 99);
	}

	/**
	 * <h3 class="en-US">Static method for check the given compression method was supported</h3>
	 * <h3 class="zh-CN">静态方法用于检查给定的压缩方式代码是否支持</h3>
	 *
	 * @param compressionMethod <span class="en-US">Compression method</span>
	 *                          <span class="zh-CN">压缩方式代码</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 */
	private static boolean supportedCompressionMethod(final int compressionMethod) {
		switch (compressionMethod) {
			case ZipGlobals.COMP_STORE:
			case ZipGlobals.COMP_DEFLATE:
			case ZipGlobals.COMP_DEFLATE64:
			case ZipGlobals.COMP_BZIP2:
			case ZipGlobals.COMP_LZMA:
			case ZipGlobals.COMP_XZ:
				return true;
			default:
				return false;
		}
	}

	/**
	 * <h3 class="en-US">Static method for get the hash length by the given hash algorithm</h3>
	 * <h3 class="zh-CN">静态方法用于获取给定的哈希算法代码结果长度</h3>
	 *
	 * @param hashAlgorithm <span class="en-US">Hash algorithm</span>
	 *                      <span class="zh-CN">哈希算法</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 */
	private static int expectedHashLength(final int hashAlgorithm) {
		switch (hashAlgorithm) {
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE:
				return 0;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_CRC32:
				return 4;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_MD5:
				return 16;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA1:
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_RIPEMD160:
				return 20;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA256:
				return 32;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA384:
				return 48;
			case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA512:
				return 64;
			default:
				return Globals.DEFAULT_VALUE_INT;
		}
	}

	private static boolean validateEncryptionFlags(final int flags) {
		int accessMode = (flags & 0x0003);
		if (accessMode != ZipGlobals.ZIP64_HEADER_ENC_FLAGS_PASSWORD
				&& accessMode != ZipGlobals.ZIP64_HEADER_ENC_FLAGS_CERTIFICATE
				&& accessMode != ZipGlobals.ZIP64_HEADER_ENC_FLAGS_BOTH) {
			return false;
		}
		return (flags & ~KNOWN_FLAGS) == 0;
	}

	/**
	 * <h3 class="en-US">Static method for validate the encryption parameters</h3>
	 * <h3 class="zh-CN">静态方法用于验证加密参数是否合法</h3>
	 *
	 * @param algorithm    <span class="en-US">Encryption algorithm code</span>
	 *                     <span class="zh-CN">加密算法代码</span>
	 * @param keyBitLength <span class="en-US">Encryption key bit length</span>
	 *                     <span class="zh-CN">加密密钥位数</span>
	 * @param flags        <span class="en-US">Credentials and procedures required for decryption</span>
	 *                     <span class="zh-CN">解密所需凭据和处理方式</span>
	 * @return <span class="en-US">Validate result</span>
	 * <span class="zh-CN">验证结果</span>
	 */
	private static boolean validateEncryptionParameters(final int algorithm, final int keyBitLength, final int flags) {
		if (algorithm == ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_NONE) {
			return keyBitLength == 0 && flags == 0;
		}
		if (!validateEncryptionFlags(flags)) {
			return false;
		}

		switch (algorithm) {
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_DES:
				return keyBitLength == 56 || keyBitLength == 64;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_RC2_OLD:
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_RC2_NEW:
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_RC4:
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_BLOWFISH:
				return keyBitLength >= 32 && keyBitLength <= 448 && (keyBitLength & 0x07) == 0;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_3DES_168:
				return keyBitLength == 168;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_3DES_112:
				return keyBitLength == 112;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_AES_128:
				return keyBitLength == 128;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_AES_192:
				return keyBitLength == 192;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_AES_256:
				return keyBitLength == 256;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_TWOFISH:
				return keyBitLength == 128 || keyBitLength == 192 || keyBitLength == 256;
			case ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_UNKNOWN:
				return keyBitLength >= 0 && validateEncryptionFlags(flags);
			default:
				return false;
		}
	}

	/**
	 * <h3 class="en-US">Read protection central directory</h3>
	 * <h3 class="zh-CN">读取保护的中央仓库信息</h3>
	 *
	 * @param decryptedStream <span class="en-US">Data input stream instance object</span>
	 *                        <span class="zh-CN">数据输入流实例对象</span>
	 * @param totalEntries    <span class="en-US">Total number of entries in the central directory</span>
	 *                        <span class="zh-CN">中央目录中的条目总数</span>
	 * @param protection      <span class="en-US">Size of central directory</span>
	 *                        <span class="zh-CN">中央目录结构占用的字节数</span>
	 * @return <span class="en-US">Central directory</span>
	 * <span class="zh-CN">中央目录</span>
	 * @throws IOException <span class="en-US">If an error occurs when read central directory</span>
	 *                     <span class="zh-CN">读取中央目录时出错</span>
	 */
	private CentralDirectory readProtectionCentralDirectory(final InputStream decryptedStream, final long totalEntries,
	                                                        final Zip64EndCentralDirectory.Protection protection)
			throws IOException {
		if (protection.getCompressedSize() < 0L || protection.getUncompressedSize() < 0L) {
			throw new ArchiveException(0x0000001A001FL);
		}

		InputStream inputStream = decryptedStream;
		BufferedInputStream sourceStream = null;
		CRC32 crc = null;
		MessageDigest digest = null;

		try {
			if (protection.compressed()) {
				switch (protection.getCompressionMethod()) {
					case ZipGlobals.COMP_STORE:
						if (protection.getCompressedSize() != protection.getUncompressedSize()) {
							throw new ArchiveException(0x0000001A001FL);
						}
						break;
					case ZipGlobals.COMP_DEFLATE:
					case ZipGlobals.COMP_DEFLATE64:
						sourceStream = new BufferedInputStream(decryptedStream, Globals.DEFAULT_BUFFER_SIZE);
						inputStream = new DeflateInputStream(sourceStream,
								protection.getCompressionMethod() == ZipGlobals.COMP_DEFLATE64);
						break;
					case ZipGlobals.COMP_BZIP2:
						sourceStream = new BufferedInputStream(decryptedStream, Globals.DEFAULT_BUFFER_SIZE);
						inputStream = new BZip2InputStream(sourceStream);
						break;
					case ZipGlobals.COMP_LZMA:
						sourceStream = new BufferedInputStream(decryptedStream, Globals.DEFAULT_BUFFER_SIZE);
						inputStream = LZMAInputStream.knownSize(sourceStream, protection.getUncompressedSize());
						break;
					case ZipGlobals.COMP_XZ:
						sourceStream = new BufferedInputStream(decryptedStream, Globals.DEFAULT_BUFFER_SIZE);
						inputStream = new XZInputStream(sourceStream, false);
						break;
					default:
						throw new ArchiveException(0x0000001B004AL);
				}
			} else if (protection.getCompressedSize() != protection.getUncompressedSize()) {
				throw new ArchiveException(0x0000001A001FL);
			}

			try {
				switch (protection.getHashAlgorithm()) {
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE:
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_CRC32:
						crc = new CRC32();
						inputStream = new CheckedInputStream(inputStream, crc);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_MD5:
						digest = MessageDigest.getInstance("MD5", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA1:
						digest = MessageDigest.getInstance("SHA-1", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_RIPEMD160:
						digest = MessageDigest.getInstance("RIPEMD160", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA256:
						digest = MessageDigest.getInstance("SHA-256", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA384:
						digest = MessageDigest.getInstance("SHA-384", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA512:
						digest = MessageDigest.getInstance("SHA-512", BC_PROVIDER);
						inputStream = new DigestInputStream(inputStream, digest);
						break;
					default:
						throw new ArchiveException(0x0000001A001FL);
				}
			} catch (NoSuchAlgorithmException e) {
				throw new ArchiveException(0x0000001A001FL, e);
			}

			CentralDirectory centralDirectory =
					readCentralDirectory(new DataInputStream(inputStream),
							totalEntries, protection.getUncompressedSize(), this.options, this.zipOptions);

			if (inputStream.read() != -1) {
				throw new ArchiveException(0x0000001A001FL);
			}

			if (sourceStream != null) {
				boolean trailingData = false;
				byte[] drainBuffer = new byte[Globals.DEFAULT_BUFFER_SIZE];
				int readLength;

				while ((readLength = sourceStream.read(drainBuffer)) != -1) {
					if (readLength > 0) {
						trailingData = true;
					}
				}

				if (trailingData) {
					throw new ArchiveException(0x0000001A001FL);
				}
			}

			if (protection.hashed()) {
				byte[] actualHash;
				if (protection.getHashAlgorithm() == ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_CRC32) {
					if (crc == null) {
						throw new ArchiveException(0x0000001A001FL);
					}
					actualHash = ByteBuffer.allocate(Integer.BYTES)
							.order(ByteOrder.LITTLE_ENDIAN)
							.putInt((int) crc.getValue())
							.array();
				} else {
					if (digest == null) {
						throw new ArchiveException(0x0000001A001FL);
					}
					actualHash = digest.digest();
				}

				if (!MessageDigest.isEqual(protection.getHashData(), actualHash)) {
					throw new ArchiveException(0x0000001A001FL);
				}
			}

			return centralDirectory;
		} finally {
			IOUtils.closeStream(inputStream);
		}
	}

	/**
	 * <h3 class="en-US">Read plain central directory</h3>
	 * <h3 class="zh-CN">读取常规中央仓库信息</h3>
	 *
	 * @param diskNumber           <span class="en-US">Split index value</span>
	 *                             <span class="zh-CN">分卷索引号</span>
	 * @param offset               <span class="en-US">Data offset value</span>
	 *                             <span class="zh-CN">数据偏移值</span>
	 * @param totalEntries         <span class="en-US">Total number of entries in the central directory</span>
	 *                             <span class="zh-CN">中央目录中的条目总数</span>
	 * @param centralDirectorySize <span class="en-US">Size of central directory</span>
	 *                             <span class="zh-CN">中央目录结构占用的字节数</span>
	 * @return <span class="en-US">Central directory</span>
	 * <span class="zh-CN">中央目录</span>
	 * @throws IOException <span class="en-US">If an error occurs when read central directory</span>
	 *                     <span class="zh-CN">读取中央目录时出错</span>
	 */
	private CentralDirectory readPlainCentralDirectory(final long diskNumber, final long offset, final long totalEntries,
	                                                   final long centralDirectorySize) throws IOException {
		this.inputStream.seek(diskNumber, offset);
		return readCentralDirectory(
				new DataInputStream(this.inputStream), totalEntries, centralDirectorySize, this.options, this.zipOptions);
	}

	/**
	 * <h3 class="en-US">Read plain central directory</h3>
	 * <h3 class="zh-CN">读取常规中央仓库信息</h3>
	 *
	 * @param sourceStream         <span class="en-US">Data input stream instance object</span>
	 *                             <span class="zh-CN">数据输入流实例对象</span>
	 * @param totalEntries         <span class="en-US">Total number of entries in the central directory</span>
	 *                             <span class="zh-CN">中央目录中的条目总数</span>
	 * @param centralDirectorySize <span class="en-US">Size of central directory</span>
	 *                             <span class="zh-CN">中央目录结构占用的字节数</span>
	 * @param options              <span class="en-US">Archive options</span>
	 *                             <span class="zh-CN">归档选项</span>
	 * @param zipOptions           <span class="en-US">ZIP options</span>
	 *                             <span class="zh-CN">ZIP 选项</span>
	 * @return <span class="en-US">Central directory</span>
	 * <span class="zh-CN">中央目录</span>
	 * @throws IOException <span class="en-US">If an error occurs when read central directory</span>
	 *                     <span class="zh-CN">读取中央目录时出错</span>
	 */
	private static CentralDirectory readCentralDirectory(final InputStream sourceStream, final long totalEntries,
	                                                     final long centralDirectorySize,
	                                                     @Nonnull final ArchiveOptions options,
	                                                     @Nonnull final ZipOptions zipOptions) throws IOException {
		long remaining = centralDirectorySize;
		InputStream directoryStream =
				new BufferedInputStream(new BoundedInputStream(sourceStream, centralDirectorySize),
						Globals.DEFAULT_BUFFER_SIZE);
		CentralDirectory centralDirectory = new CentralDirectory(zipOptions.getDuplicatePolicy());

		byte[] readBuffer;
		DataInputStream inputStream;
		if (remaining >= 8L) {
			PushbackInputStream pushbackInputStream = new PushbackInputStream(directoryStream, 8);
			inputStream = new DataInputStream(pushbackInputStream);
			readBuffer = new byte[8];
			inputStream.readFully(readBuffer);
			if (RawUtils.readUnsignedInt(readBuffer, 0, ByteOrder.LITTLE_ENDIAN) == ZipGlobals.ARCEXTDATREC) {
				long fieldLength = RawUtils.readUnsignedInt(readBuffer, 4, ByteOrder.LITTLE_ENDIAN);
				if (fieldLength > Integer.MAX_VALUE || fieldLength > remaining - 8L) {
					throw new ArchiveException(0x0000001A001BL);
				}
				byte[] extraData = new byte[(int) fieldLength];
				inputStream.readFully(extraData);
				centralDirectory.setArchiveExtraData(extraData);
				remaining -= (8L + fieldLength);
			} else {
				pushbackInputStream.unread(readBuffer);
			}
		} else {
			inputStream = new DataInputStream(directoryStream);
		}

		readBuffer = new byte[CENTRAL_FILE_HEADER_FIXED_SIZE];
		List<GeneralFileHeader> fileHeaders = new ArrayList<>();
		for (long i = 0; i < totalEntries; i++) {
			if (remaining < CENTRAL_FILE_HEADER_FIXED_SIZE) {
				throw new ArchiveException(0x0000001A001CL);
			}
			inputStream.readFully(readBuffer);
			if (RawUtils.readInt(readBuffer, 0, ByteOrder.LITTLE_ENDIAN) != ZipGlobals.CENSIG) {
				throw new ArchiveException(0x0000001A000CL);
			}
			remaining -= CENTRAL_FILE_HEADER_FIXED_SIZE;

			GeneralFileHeader fileHeader = new GeneralFileHeader();
			fileHeader.setMadeVersion(RawUtils.readUnsignedShort(readBuffer, 4, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setExtractNeeded(RawUtils.readUnsignedShort(readBuffer, 6, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setGeneralPurpose(RawUtils.readUnsignedShort(readBuffer, 8, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setCompressionMethod(RawUtils.readUnsignedShort(readBuffer, 10, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setLastModifiedTime(RawUtils.readUnsignedShort(readBuffer, 12, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setLastModifiedDate(RawUtils.readUnsignedShort(readBuffer, 14, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setCrc32(RawUtils.readUnsignedInt(readBuffer, 16, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setCompressedSize(RawUtils.readUnsignedInt(readBuffer, 20, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setUncompressedSize(RawUtils.readUnsignedInt(readBuffer, 24, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setNameLength(RawUtils.readUnsignedShort(readBuffer, 28, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setExtraFieldLength(RawUtils.readUnsignedShort(readBuffer, 30, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setCommentLength(RawUtils.readUnsignedShort(readBuffer, 32, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setDiskNumberStart(RawUtils.readUnsignedShort(readBuffer, 34, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setInternalFileAttr(RawUtils.readUnsignedShort(readBuffer, 36, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setExternalFileAttr(RawUtils.readUnsignedInt(readBuffer, 38, ByteOrder.LITTLE_ENDIAN));
			fileHeader.setOffsetLocalHeader(RawUtils.readUnsignedInt(readBuffer, 42, ByteOrder.LITTLE_ENDIAN));

			long totalLength =
					(long) fileHeader.getNameLength() + fileHeader.getExtraFieldLength() + fileHeader.getCommentLength();
			if (totalLength > remaining) {
				throw new ArchiveException(0x0000001A001CL);
			}

			Charset charset = fileHeader.utf8Encoded() ? StandardCharsets.UTF_8 : options.getCharset();
			if (fileHeader.getNameLength() > 0) {
				byte[] nameBuffer = new byte[fileHeader.getNameLength()];
				inputStream.readFully(nameBuffer);
				String entryPath = new String(nameBuffer, charset);
				if (options.isStrict()) {
					validateEntryPath(entryPath);
				}
				fileHeader.setEntryPath(entryPath);
			} else {
				fileHeader.setEntryPath(null);
			}

			//  Read extra field if exists
			if (fileHeader.getExtraFieldLength() > 0) {
				byte[] extraData = new byte[fileHeader.getExtraFieldLength()];
				inputStream.readFully(extraData);
				fileHeader.setExtraDataRecords(readExtraDataRecords(extraData));
			}

			//  Read Zip64 extended information
			readGeneralZip64ExtendedInformation(fileHeader);

			//  Read encryption information
			readAesEncryptionInformation(fileHeader);
			if (fileHeader.encryptionMethod() == ZipGlobals.ENC_METHOD_STRONG) {
				readStrongEncryptionInformation(fileHeader);
			}

			if (fileHeader.getCommentLength() > 0) {
				byte[] commentBuffer = new byte[fileHeader.getCommentLength()];
				inputStream.readFully(commentBuffer);
				fileHeader.setFileComment(
						new String(commentBuffer, fileHeader.utf8Encoded() ? StandardCharsets.UTF_8 : charset));
			}
			fileHeaders.add(fileHeader);

			remaining -= totalLength;
		}

		centralDirectory.setFileHeaders(fileHeaders);

		if (remaining == 0L) {
			centralDirectory.setSignatureData(new byte[0]);
		} else {
			if (remaining < 6L) {
				throw new ArchiveException(0x0000001A001CL);
			}
			byte[] dataBytes = new byte[6];
			inputStream.readFully(dataBytes);
			remaining -= 6L;
			if (RawUtils.readInt(dataBytes, 0, ByteOrder.LITTLE_ENDIAN) != ZipGlobals.DIGSIG) {
				throw new ArchiveException(0x0000001A000CL);
			}
			int length = RawUtils.readUnsignedShort(dataBytes, 4, ByteOrder.LITTLE_ENDIAN);
			if (length != remaining) {
				throw new ArchiveException(0x0000001A001CL);
			}
			byte[] signatureData = new byte[length];
			inputStream.readFully(signatureData);
			centralDirectory.setSignatureData(signatureData);
		}

		return centralDirectory;
	}

	/**
	 * <h3 class="en-US">Check weather the given entry path is valid</h3>
	 * <h3 class="zh-CN">检查给定的条目路径是否合法</h3>
	 *
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 * @throws ArchiveException <span class="en-US">Entry path invalid</span>
	 *                          <span class="zh-CN">路径非法</span>
	 */
	private static void validateEntryPath(final String entryPath) throws ArchiveException {
		if (entryPath == null || entryPath.isEmpty()) {
			return;
		}

		if (entryPath.indexOf('\0') >= 0) {
			throw new ArchiveException(0x0000001A001FL, entryPath);
		}
		if (entryPath.startsWith("/")) {
			throw new ArchiveException(0x0000001A001FL, entryPath);
		}
		if (entryPath.startsWith("\\")) {
			throw new ArchiveException(0x0000001A001FL, entryPath);
		}
		if (entryPath.length() >= 2) {
			char firstChar = entryPath.charAt(0);
			boolean driveLetter = (firstChar >= 'A' && firstChar <= 'Z') || (firstChar >= 'a' && firstChar <= 'z');
			if (driveLetter && entryPath.charAt(1) == ':') {
				throw new ArchiveException(0x0000001A001FL, entryPath);
			}
		}
		if (entryPath.indexOf('\\') >= 0) {
			throw new ArchiveException(0x0000001A001FL, entryPath);
		}
		for (String pathSegment : entryPath.split("/", -1)) {
			if ("..".equals(pathSegment)) {
				throw new ArchiveException(0x0000001A001FL, entryPath);
			}
		}
	}

	/**
	 * <h3 class="en-US">Check the given entry path is valid and return formatted entry path</h3>
	 * <h3 class="zh-CN">检查条目路径并返回符合规则的条目路径</h3>
	 *
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 * @return <span class="en-US">Formatted entry path</span>
	 * <span class="zh-CN">符合规则的条目路径</span>
	 * @throws IOException <span class="en-US">Unsafe entry path</span>
	 *                     <span class="zh-CN">不安全的条目路径</span>
	 */
	@Nonnull
	private String checkedEntryPath(final String entryPath) throws IOException {
		if (entryPath == null || StringUtils.isEmpty(entryPath.trim())) {
			throw new ArchiveException(0x0000001A0001L);
		}
		String path = StringUtils.replace(entryPath.trim(), "\\", ZipGlobals.DEFAULT_ZIP_PAGE_SEPARATOR);
		if (path.indexOf('\0') >= 0 || path.startsWith("/")) {
			throw new ArchiveException(0x0000001A0034L, entryPath);
		}
		if (path.length() >= 2) {
			char first = path.charAt(0);
			boolean driveLetter = (first >= 'A' && first <= 'Z') || (first >= 'a' && first <= 'z');
			if (driveLetter && path.charAt(1) == ':') {
				throw new ArchiveException(0x0000001A0034L, entryPath);
			}
		}
		for (String segment : path.split(ZipGlobals.DEFAULT_ZIP_PAGE_SEPARATOR, -1)) {
			if ("..".equals(segment)) {
				throw new ArchiveException(0x0000001A001FL, entryPath);
			}
		}
		return path;
	}

	/**
	 * <h3 class="en-US">Extract to the target path</h3>
	 * <h3 class="zh-CN">释放到目标地址</h3>
	 *
	 * @param adaptor    <span class="en-US">Zip operator</span>
	 *                   <span class="zh-CN">Zip 适配器</span>
	 * @param path       <span class="en-US">The target path</span>
	 *                   <span class="zh-CN">目标地址</span>
	 * @param fileHeader <span class="en-US">File header</span>
	 *                   <span class="zh-CN">文件头</span>
	 * @param options    <span class="en-US">Extract options</span>
	 *                   <span class="zh-CN">解压选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when extract files</span>
	 *                     <span class="zh-CN">释放文件执行中出错</span>
	 */
	public static void extract(@Nonnull final ZipAdaptor adaptor, @Nonnull final Path path,
	                           @Nonnull final FileHeader fileHeader, @Nonnull final ExtractOptions options)
			throws IOException {
		Path root = path.toAbsolutePath().normalize();
		if (options.isCreateDirectories()) {
			Files.createDirectories(root);
		}
		String normalizedName = fileHeader.getEntryPath().replace('\\', '/');
		Path target;

		try {
			target = root.resolve(normalizedName).normalize();
		} catch (InvalidPathException e) {
			if (skipUnsafeEntry(options, 0x0000001A0036L, fileHeader.getEntryPath())) {
				return;
			}
			throw e;
		}

		if (!target.startsWith(root)) {
			if (options.getUnsafePolicy() == UnsafePolicy.SKIP) {
				return;
			}
			throw new ArchiveException(0x0000001A0034L, fileHeader.getEntryPath());
		}

		try {
			switch (fileHeader.entryType()) {
				case DIRECTORY:
					if (adaptor.extractDirectory(target, fileHeader, options)) {
						EntryMetaData.applyBeforePublish(target, fileHeader, options, adaptor.options, adaptor.zipOptions);
						EntryMetaData.applyDosAttributes(target, fileHeader, options);
					}
					break;
				case FILE:
					try (ResourceReader reader = adaptor.openReader(fileHeader)) {
						reader.extract(target, options);
					} catch (Exception e) {
						throw (e instanceof IOException) ? (IOException) e : new IOException(e);
					}
					break;
				case SYMBOLIC_LINK:
					if (options.isAllowSymbolicLinks()) {
						try (ResourceReader reader = adaptor.openReader(fileHeader)) {
							adaptor.createLink(target, root, reader, fileHeader, options);
						} catch (Exception e) {
							throw (e instanceof IOException) ? (IOException) e : new IOException(e);
						}
					} else {
						if (skipUnsafeEntry(options, 0x0000001A0038L, fileHeader.getEntryPath())) {
							return;
						}
					}
					break;
				case HARD_LINK:
					if (options.isAllowHardLinks()) {
						adaptor.createLink(target, root, null, fileHeader, options);
					} else {
						if (skipUnsafeEntry(options, 0x0000001A0038L, fileHeader.getEntryPath())) {
							return;
						}
					}
					break;
				default:
					throw new ArchiveException(0x0000001A0039L, fileHeader.getEntryPath());
			}
		} catch (UnsafeEntryException e) {
			throw e;
		} catch (IOException e) {
			if (!options.isContinueOnError()) {
				throw e;
			}
		}
	}

	@Override
	public void extract(final Path path, final ExtractOptions options) throws IOException {
		if (this.openMode() == OpenMode.CREATE) {
			throw new ArchiveException(0x0000001A0045L);
		}
		Path root = path.toAbsolutePath().normalize();
		if (options.isCreateDirectories()) {
			Files.createDirectories(root);
		}

		TreeMap<Path, GeneralFileHeader> pendingDirectories =
				new TreeMap<>(Comparator.comparingInt(Path::getNameCount).reversed().thenComparing(Path::toString));
		LinkedHashMap<Path, GeneralFileHeader> pendingEntries = new LinkedHashMap<>();
		for (GeneralFileHeader fileHeader : this.centralDirectory.entryHeaders()) {
			String normalizedName = fileHeader.getEntryPath().replace('\\', '/');
			Path target;

			try {
				target = root.resolve(normalizedName).normalize();
			} catch (InvalidPathException e) {
				if (skipUnsafeEntry(options, 0x0000001A0036L, fileHeader.getEntryPath())) {
					continue;
				}
				throw e;
			}

			if (!target.startsWith(root)) {
				if (options.getUnsafePolicy() == UnsafePolicy.SKIP) {
					continue;
				}
				throw new ArchiveException(0x0000001A0034L, fileHeader.getEntryPath());
			}

			try {
				ArchiveFile.validateParentComponents(root, target);
			} catch (IOException e) {
				if (options.getUnsafePolicy() == UnsafePolicy.SKIP) {
					continue;
				}
				throw e;
			}

			try {
				switch (fileHeader.entryType()) {
					case DIRECTORY:
						if (this.extractDirectory(target, fileHeader, options)) {
							pendingDirectories.put(target, fileHeader);
						}
						break;
					case FILE:
						try (ResourceReader reader = this.openReader(fileHeader)) {
							reader.extract(target, options);
						} catch (Exception e) {
							throw (e instanceof IOException) ? (IOException) e : new IOException(e);
						}
						break;
					case SYMBOLIC_LINK:
						if (!options.isAllowSymbolicLinks()) {
							if (skipUnsafeEntry(options, 0x0000001A0038L, fileHeader.getEntryPath())) {
								continue;
							}
						}

						try (ResourceReader reader = this.openReader(fileHeader)) {
							this.createLink(target, root, reader, fileHeader, options);
						} catch (Exception e) {
							throw (e instanceof IOException) ? (IOException) e : new IOException(e);
						}
						break;
					case HARD_LINK:
						if (!options.isAllowHardLinks()) {
							skipUnsafeEntry(options, 0x0000001A0038L, fileHeader.getEntryPath());
							continue;
						}
						pendingEntries.put(target, fileHeader);
						break;
					default:
						throw new ArchiveException(0x0000001A0039L, fileHeader.getEntryPath());
				}
			} catch (UnsafeEntryException e) {
				throw e;
			} catch (IOException e) {
				if (!options.isContinueOnError()) {
					throw e;
				}
			}
		}

		this.extractPendingHardLinks(root, pendingEntries, options);

		for (Map.Entry<Path, GeneralFileHeader> entry : pendingDirectories.entrySet()) {
			try {
				EntryMetaData.applyBeforePublish(entry.getKey(), entry.getValue(), options, this.options, this.zipOptions);
				EntryMetaData.applyDosAttributes(entry.getKey(), entry.getValue(), options);
			} catch (IOException e) {
				if (!options.isContinueOnError()) {
					throw e;
				}
			}
		}
	}

	@Override
	public void remove(final ArchiveEntry archiveEntry) throws IOException {
		if (OpenMode.EDIT != this.openMode()) {
			throw new ArchiveException(0x0000001A0003L);
		}
		this.ensureActive();
		if (!this.removeEntries.contains(archiveEntry.getEntryPath())) {
			this.removeEntries.add(archiveEntry.getEntryPath());
			if (archiveEntry.getEntryType() == EntryType.DIRECTORY) {
				for (String entryPath : this.entries.keySet()) {
					if (entryPath.startsWith(archiveEntry.getEntryPath()) && !this.removeEntries.contains(entryPath)) {
						this.removeEntries.add(entryPath);
					}
				}
			}
		}
	}

	@Override
	public void commit() throws IOException {
		if (this.state == SessionState.COMMITTED) {
			return;
		}

		if (OpenMode.READ == this.openMode()) {
			throw new ArchiveException(0x0000001A0002L);
		}

		if (this.state != SessionState.ACTIVE) {
			throw new ArchiveException(0x0000001A0049L, SessionState.ACTIVE, this.state);
		}

		if (!this.registerWriters.isEmpty()) {
			throw new ArchiveException(0x0000001A004AL);
		}

		if (this.openMode != OpenMode.CREATE && this.newEntries.isEmpty() && this.removeEntries.isEmpty()) {
			this.state = SessionState.COMMITTED;
			return;
		}

		this.state = SessionState.COMMITING;
		try {
			Path outputDirectory = Files.createTempDirectory(this.tempDirectory, "output-");

			Map<Path, Path> publishFiles;
			try (ZipArchiveOutputStream outputStream =
					     new ZipArchiveOutputStream(outputDirectory, this.dataFile, this.zipOptions)) {
				this.processArchive(outputStream);
				outputStream.finish();
				publishFiles = outputStream.publishFiles();
			}

			List<Path> originalVolumes = this.inputStream.existVolumes();
			this.inputStream.close();

			this.preserveWorkspace = true;
			publishFiles(publishFiles, originalVolumes, outputDirectory.resolve("backup"));
			this.state = SessionState.COMMITTED;
			this.preserveWorkspace = false;

			this.newEntries.clear();
			this.removeEntries.clear();
		} catch (IOException | RuntimeException e) {
			this.state = SessionState.FAILED;
			throw e;
		}
	}

	@Override
	public void rollback() throws IOException {
		if (OpenMode.READ == this.openMode()) {
			throw new ArchiveException(0x0000001A0002L);
		}
		if (this.state == SessionState.COMMITTED) {
			throw new IOException("Archive has already been committed");
		}

		this.state = SessionState.ROLLED_BACK;
		this.closePendingWriters();
		this.newEntries.clear();
		this.removeEntries.clear();
		this.deleteWorkspace();
	}

	@Override
	public void close() throws IOException {
		if (this.state == SessionState.CLOSED) {
			return;
		}

		IOException failure = null;

		try {
			try {
				this.closePendingWriters();
			} catch (IOException | RuntimeException e) {
				failure = (e instanceof IOException) ? (IOException) e : new IOException(e);
			}

			try {
				this.inputStream.close();
				this.deleteUncommittedTarget();
			} catch (IOException | RuntimeException e) {
				if (failure == null) {
					failure = (e instanceof IOException) ? (IOException) e : new IOException(e);
				} else {
					failure.addSuppressed(e);
				}
			}

			try {
				this.deleteWorkspace();
			} catch (IOException | RuntimeException e) {
				if (failure == null) {
					failure = (e instanceof IOException) ? (IOException) e : new IOException(e);
				} else {
					failure.addSuppressed(e);
				}
			}
		} finally {
			this.registerWriters.clear();
			this.newEntries.clear();
			this.removeEntries.clear();
			this.entries.clear();

			this.centralDirectory = null;
			this.endOfCentralDirectory = null;
			this.zip64EndCentralDirectory = null;
			this.state = SessionState.CLOSED;
		}

		if (failure != null) {
			throw failure;
		}
	}

	/**
	 * <h3 class="en-US">Register modify or add new entry information</h3>
	 * <h3 class="zh-CN">注册修改/新增条目信息</h3>
	 *
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 */
	public void modifyEntry(final String entryPath) throws IOException {
		this.ensureActive();
		if (this.registerWriters.containsKey(entryPath)) {
			ZipEntryResourceWriter resourceWriter = this.registerWriters.remove(entryPath);
			this.newEntries.put(entryPath, resourceWriter.fileHeader());
			resourceWriter.close();
		}
	}

	/**
	 * <h3 class="en-US">Check whether the file header requires CRC verification.</h3>
	 * <h3 class="zh-CN">检查文件头是否要求核验 CRC</h3>
	 *
	 * @param fileHeader <span class="en-US">File header</span>
	 *                   <span class="zh-CN">文件头</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 */
	public static boolean verifyCRC(final FileHeader fileHeader) {
		EncryptionInfo encryptionInfo = fileHeader.getEncryptionInfo();

		if (encryptionInfo instanceof AesEncryptionInfo) {
			return ((AesEncryptionInfo) encryptionInfo).getVendor() == AesVendor.AE_1;
		}
		return true;
	}

	/**
	 * <h3 class="en-US">Safe path</h3>
	 * <h3 class="zh-CN">安全路径</h3>
	 *
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 * @return <span class="en-US">Safe path</span>
	 * <span class="zh-CN">安全路径</span>
	 */
	public static String safePath(final String entryPath) {
		String entryKey = StringUtils.replace(entryPath, "\\", ZipGlobals.DEFAULT_ZIP_PAGE_SEPARATOR);
		if (StringUtils.isEmpty(entryKey)) {
			return Globals.DEFAULT_VALUE_STRING;
		}
		return entryKey;
	}

	/**
	 * <h3 class="en-US">Move the temporary file to the target path</h3>
	 * <h3 class="zh-CN">移动临时文件到目标地址</h3>
	 *
	 * @param temporary <span class="en-US">The temporary path</span>
	 *                  <span class="zh-CN">临时文件地址</span>
	 * @param target    <span class="en-US">The target path</span>
	 *                  <span class="zh-CN">目标地址</span>
	 * @param options   <span class="en-US">Extract options</span>
	 *                  <span class="zh-CN">解压选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when move files</span>
	 *                     <span class="zh-CN">释放文件执行中出错</span>
	 */
	public static void temporaryToTarget(final Path temporary, final Path target, final ExtractOptions options)
			throws IOException {
		CopyOption[] copyOptions = (options.getOverrideMode() == OverrideMode.NEVER)
				? new CopyOption[]{StandardCopyOption.ATOMIC_MOVE}
				: new CopyOption[]{StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING};

		try {
			Files.move(temporary, target, copyOptions);
		} catch (AtomicMoveNotSupportedException e) {
			if (options.getOverrideMode() == OverrideMode.NEVER) {
				Files.move(temporary, target);
			} else {
				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	/**
	 * <h3 class="en-US">Extract link to the target path</h3>
	 * <h3 class="zh-CN">释放连接到指定位置</h3>
	 *
	 * @param destination <span class="en-US">Destination</span>
	 *                    <span class="zh-CN">精确落点</span>
	 * @param header      <span class="en-US">File header</span>
	 *                    <span class="zh-CN">文件头</span>
	 * @param reader      <span class="en-US">Resource reader</span>
	 *                    <span class="zh-CN">资源读取器</span>
	 * @param options     <span class="en-US">Extract options</span>
	 *                    <span class="zh-CN">解压选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when extract link</span>
	 *                     <span class="zh-CN">释放文件执行中出错</span>
	 */
	public void extractLinkTo(final Path destination, final FileHeader header, final ResourceReader reader,
	                          final ExtractOptions options) throws IOException {
		Path target = destination.toAbsolutePath().normalize();
		Path root = target.getParent();
		if (root == null) {
			throw new ArchiveException(0x0000001A002BL);
		}

		EntryType type = header.entryType();
		if (type != EntryType.SYMBOLIC_LINK && type != EntryType.HARD_LINK) {
			throw new ArchiveException(0x0000001A0039L, header.getEntryPath());
		}
		if ((type == EntryType.SYMBOLIC_LINK && !options.isAllowSymbolicLinks())
				|| (type == EntryType.HARD_LINK && !options.isAllowHardLinks())) {
			skipUnsafeEntry(options, 0x0000001A0038L, header.getEntryPath());
			return;
		}

		try {
			if (!allowLinkLocation(target.getRoot(), target, header, options)) {
				return;
			}
			if (options.isCreateDirectories()) {
				Files.createDirectories(root);
			} else if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
				throw new ArchiveException(0x0000001A002CL);
			}

			this.createLink(target, root, reader, header, options);
		} catch (UnsafeEntryException e) {
			throw e;
		} catch (IOException e) {
			if (!options.isContinueOnError()) {
				throw e;
			}
		}
	}

	/**
	 * <h3 class="en-US">Generate zip options for merge split archive files</h3>
	 * <h3 class="zh-CN">生成合并分卷文件的 Zip 选项</h3>
	 *
	 * @return <span class="en-US">Zip options</span>
	 * <span class="zh-CN">Zip 选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when generate zip options</span>
	 *                     <span class="zh-CN">生成选项时出错</span>
	 */
	private ZipOptions mergeOptions() throws IOException {
		ZipOptions.Builder optionsBuilder =
				ZipOptions.newBuilder().splitArchive(false, Globals.DEFAULT_VALUE_LONG)
						.compressionAlgorithm(this.zipOptions.getAlgorithm())
						.compressionLevel(this.zipOptions.getCompressionLevel())
						.zip64Mode((this.zip64EndCentralDirectory == null)
								? this.zipOptions.getZip64Mode()
								: Zip64Mode.ALWAYS);

		if (this.zip64EndCentralDirectory != null && this.zip64EndCentralDirectory.getProtection() != null) {
			Zip64EndCentralDirectory.Protection protection = this.zip64EndCentralDirectory.getProtection();

			switch (protection.getCompressionMethod()) {
				case ZipGlobals.COMP_STORE:
					break;
				case ZipGlobals.COMP_DEFLATE:
					optionsBuilder.compressionAlgorithm(CompressionAlgorithm.DEFLATE);
					break;
				case ZipGlobals.COMP_DEFLATE64:
					optionsBuilder.compressionAlgorithm(CompressionAlgorithm.DEFLATE64);
					break;
				case ZipGlobals.COMP_BZIP2:
					optionsBuilder.compressionAlgorithm(CompressionAlgorithm.BZIP2);
					break;
				case ZipGlobals.COMP_LZMA:
					optionsBuilder.compressionAlgorithm(CompressionAlgorithm.LZMA1);
					break;
				case ZipGlobals.COMP_XZ:
					optionsBuilder.compressionAlgorithm(CompressionAlgorithm.LZMA2);
					break;
				default:
					throw new ArchiveException(0x0000001B004AL);
			}

			if (protection.compressed()) {
				optionsBuilder.enableCentralDirectoryCompress();
			} else {
				optionsBuilder.disableCentralDirectoryCompress();
			}

			if (protection.encrypted()) {
				StrongAccessMode mode = StrongAccessMode.from(protection.getFlags());

				if (mode.useCertificate()) {
					StrongDecryptionHeader sourceHeader = this.centralDecryptionHeader;
					if (sourceHeader == null || sourceHeader.getRecipients() == null) {
						throw new IOException("Missing source recipient metadata");
					}
					StrongKey.verifyRecipients(sourceHeader.getRecipients(), this.zipOptions.getCentralDirectoryRecipients());
					optionsBuilder.centralDirectoryCrypto(protection.getAlgorithm(), protection.getKeyBitLength(),
							mode, this.zipOptions.getCentralDirectoryRecipients());
				} else {
					optionsBuilder.centralDirectoryCrypto(protection.getAlgorithm(), protection.getKeyBitLength(),
							StrongAccessMode.PASSWORD, List.of());
				}

				if (StrongKey.writeFlags(protection.getAlgorithm(), mode) != protection.getFlags()) {
					throw new IOException("Rewriting this source wrapping profile requires an explicit re-encryption policy");
				}
			}

			optionsBuilder.centralDirectoryHash(protection.getHashAlgorithm());
		}

		return optionsBuilder.build();
	}

	/**
	 * <h3 class="en-US">Delete uncommitted target file</h3>
	 * <h3 class="zh-CN">删除未提交的目标文件</h3>
	 *
	 * @throws IOException <span class="en-US">If an error occurs when delete files</span>
	 *                     <span class="zh-CN">删除文件出错</span>
	 */
	private void deleteUncommittedTarget() throws IOException {
		if (this.openMode() != OpenMode.CREATE || this.state == SessionState.COMMITTED || this.preserveWorkspace) {
			return;
		}

		Path target = Path.of(this.filePath).toAbsolutePath().normalize();
		if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
			return;
		}
		if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || Files.size(target) != 0L) {
			throw new IOException("Unexpected ZIP placeholder: " + target);
		}
		Files.deleteIfExists(target);
	}

	/**
	 * <h3 class="en-US">Ensure current adaptor state in ACTIVE</h3>
	 * <h3 class="zh-CN">确认处于 ACTIVE 状态</h3>
	 *
	 * @throws IOException <span class="en-US">State is not ACTIVE</span>
	 *                     <span class="zh-CN">状态错误</span>
	 */
	private void ensureActive() throws IOException {
		if (this.state != SessionState.ACTIVE) {
			throw new ArchiveException(0x0000001A0045L, SessionState.ACTIVE, this.state);
		}
	}

	/**
	 * <h3 class="en-US">Register entry</h3>
	 * <h3 class="zh-CN">注册条目</h3>
	 *
	 * @param archiveEntry <span class="en-US">Archive entry</span>
	 *                     <span class="zh-CN">归档条目</span>
	 * @throws IOException <span class="en-US">If an error occurs when register entry</span>
	 *                     <span class="zh-CN">注册过程中出错</span>
	 */
	private void registerEntry(final ArchiveEntry archiveEntry) throws IOException {
		String entryKey = StringUtils.replace(archiveEntry.getEntryPath(),
				"\\", ZipGlobals.DEFAULT_ZIP_PAGE_SEPARATOR);
		if (StringUtils.isEmpty(entryKey)) {
			throw new ArchiveException(0x0000001A0001L);
		}
		if (this.entries.containsKey(entryKey)) {
			switch (this.zipOptions.getDuplicatePolicy()) {
				case FIRST:
					return;
				case LAST:
					this.entries.remove(entryKey);
					this.entries.put(entryKey, archiveEntry);
					break;
				case REJECT:
					throw new ArchiveException(0x0000001A003FL, archiveEntry.getEntryPath());
			}
		} else {
			this.entries.put(entryKey, archiveEntry);
		}
	}

	/**
	 * <h3 class="en-US">Calculate entry path nesting depth</h3>
	 * <h3 class="zh-CN">计算条目路径深度</h3>
	 *
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 * @return <span class="en-US">Calculate result</span>
	 * <span class="zh-CN">计算结果</span>
	 */
	private static int nestingDepth(final String entryPath) {
		String normalized = entryPath.replace('\\', '/');
		int count = 0;
		for (String component : normalized.split("/")) {
			if (component.isEmpty() || ".".equals(component)) {
				continue;
			}

			if ("..".equals(component)) {
				return Globals.DEFAULT_VALUE_INT;
			}
			count++;
		}
		return count;
	}

	/**
	 * <h3 class="en-US">Get the resource reader instance object by the given general file header</h3>
	 * <h3 class="zh-CN">获得指定通用文件头对应的资源读取器实例对象</h3>
	 *
	 * @param fileHeader <span class="en-US">General file header</span>
	 *                   <span class="zh-CN">通用文件头</span>
	 * @return <span class="en-US">The resource read instance object</span>
	 * <span class="zh-CN">资源读取器实例对象</span>
	 * @throws IOException <span class="en-US">If an error occurs when initialize the resource read instance object</span>
	 *                     <span class="zh-CN">初始化资源读取器实例对象时出错</span>
	 */
	@Nonnull
	private ResourceReader openReader(final FileHeader fileHeader) throws IOException {
		LocalFileHeader localFileHeader;
		if (fileHeader instanceof GeneralFileHeader) {
			localFileHeader = this.readLocalFileHeader((GeneralFileHeader) fileHeader);
		} else {
			localFileHeader = (LocalFileHeader) fileHeader;
		}
		return new ZipEntryResourceReader(this.inputStream.newStream(), this, this.options,
				this.zipOptions, localFileHeader, fileHeader);
	}

	/**
	 * <h3 class="en-US">Extract target directory</h3>
	 * <h3 class="zh-CN">创建指定目录</h3>
	 *
	 * @param target     <span class="en-US">The target path</span>
	 *                   <span class="zh-CN">目标地址</span>
	 * @param fileHeader <span class="en-US">General file header</span>
	 *                   <span class="zh-CN">通用文件头</span>
	 * @param options    <span class="en-US">Extract options</span>
	 *                   <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Execute result</span>
	 * <span class="zh-CN">执行结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when extract files</span>
	 *                     <span class="zh-CN">释放文件执行中出错</span>
	 */
	private boolean extractDirectory(final Path target, final FileHeader fileHeader, final ExtractOptions options)
			throws IOException {
		Instant lastModified = fileHeader.modifiedInstant(this.zipOptions.getTimeZone(), this.options.isStrict());

		if (ArchiveFile.existsTarget(target, options.getOverrideMode(), lastModified)) {
			return false;
		}

		if (!options.isCreateDirectories()) {
			return Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS);
		}

		if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
				&& !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
			Files.delete(target);
		}

		Files.createDirectories(target);
		return true;
	}

	/**
	 * <h3 class="en-US">Read symbolic link target address</h3>
	 * <h3 class="zh-CN">读取软连接目标地址</h3>
	 *
	 * @param reader     <span class="en-US">Resource reader</span>
	 *                   <span class="zh-CN">资源读取器</span>
	 * @param fileHeader <span class="en-US">General file header</span>
	 *                   <span class="zh-CN">通用文件头</span>
	 * @return <span class="en-US">Symbolic link target address</span>
	 * <span class="zh-CN">软连接目标地址</span>
	 * @throws IOException <span class="en-US">If an error occurs when read symbolic link target address</span>
	 *                     <span class="zh-CN">读取软连接目标地址出错</span>
	 */
	private String targetText(@Nonnull ResourceReader reader, final FileHeader fileHeader) throws IOException {
		if (fileHeader.entryType() != EntryType.SYMBOLIC_LINK) {
			return Globals.DEFAULT_VALUE_STRING;
		}
		long expectedLength = fileHeader.getUncompressedSize();
		CRC32 crc = new CRC32();

		try (InputStream inputStream = reader.openStream()) {
			ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
			byte[] readBuffer = new byte[Globals.DEFAULT_BUFFER_SIZE];
			long readLength = 0L;
			int readLen;
			while ((readLen = inputStream.read(readBuffer)) != -1) {
				if (readLen == 0) {
					continue;
				}
				try {
					readLength = Math.addExact(readLength, readLen);
				} catch (ArithmeticException e) {
					throw new ArchiveException(0x0000001A002FL);
				}
				if (readLength > expectedLength) {
					throw new ArchiveException(0x0000001A002FL);
				}
				crc.update(readBuffer, 0, readLen);
				outputStream.write(readBuffer, 0, readLen);
			}

			if (readLength != expectedLength) {
				throw new ArchiveException(0x0000001A002FL);
			}

			if (this.options.isVerify() && verifyCRC(fileHeader) && crc.getValue() != fileHeader.getCrc32()) {
				throw new ArchiveException(0x0000001A0032L);
			}
			return outputStream.toString(options.getCharset());
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException(e);
		}
	}

	/**
	 * <h3 class="en-US">Create link</h3>
	 * <h3 class="zh-CN">创建连接</h3>
	 *
	 * @param target         <span class="en-US">The target path</span>
	 *                       <span class="zh-CN">目标地址</span>
	 * @param root           <span class="en-US">The root path</span>
	 *                       <span class="zh-CN">根路径</span>
	 * @param fileHeader     <span class="en-US">General file header</span>
	 *                       <span class="zh-CN">通用文件头</span>
	 * @param extractOptions <span class="en-US">Extract options</span>
	 *                       <span class="zh-CN">解压选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when create link</span>
	 *                     <span class="zh-CN">创建连接出错</span>
	 */
	private void createLink(final Path target, final Path root, final ResourceReader reader,
	                        final FileHeader fileHeader, final ExtractOptions extractOptions) throws IOException {
		if (fileHeader.entryType() == EntryType.HARD_LINK) {
			Path source = hardLinkSource(root, target, fileHeader, extractOptions);
			if (source != null) {
				this.createHardLink(root, target, source, fileHeader, extractOptions);
			}
			return;
		}

		Path linkText = readRelativeLinkPath(this.targetText(reader, fileHeader), fileHeader, extractOptions);
		if (linkText != null && prepareLinkParent(root, target, fileHeader, extractOptions)) {
			Path parent = target.getParent();
			Path resolved = resolveSymbolicLinkTarget(root, parent, linkText);
			if (resolved == null) {
				skipUnsafeEntry(extractOptions, 0x0000001A0037L, fileHeader.getEntryPath());
				return;
			}

			Path relative = parent.toRealPath().relativize(resolved);
			this.publishLink(root, target,
					relative.toString().isEmpty() ? Path.of(".") : relative,
					true, fileHeader, extractOptions);
		}
	}

	/**
	 * <h3 class="en-US">Read relative link path</h3>
	 * <h3 class="zh-CN">读取真实连接路径</h3>
	 *
	 * @param text    <span class="en-US">Target path text</span>
	 *                <span class="zh-CN">目标地址字符串</span>
	 * @param header  <span class="en-US">General file header</span>
	 *                <span class="zh-CN">通用文件头</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Relative link path</span>
	 * <span class="zh-CN">真实连接路径</span>
	 * @throws IOException <span class="en-US">If an error occurs when read relative link path</span>
	 *                     <span class="zh-CN">执行过程中出错</span>
	 */
	private static Path readRelativeLinkPath(final String text, final FileHeader header, final ExtractOptions options)
			throws IOException {
		if (text == null || text.isEmpty()) {
			skipUnsafeEntry(options, 0x0000001A0036L, header.getEntryPath());
			return null;
		}

		Path path;
		try {
			path = Paths.get(text);
		} catch (InvalidPathException e) {
			skipUnsafeEntry(options, 0x0000001A0036L, header.getEntryPath());
			return null;
		}
		if (path.getRoot() != null) {
			skipUnsafeEntry(options, 0x0000001A0035L, header.getEntryPath());
			return null;
		}
		return path;
	}

	/**
	 * <h3 class="en-US">Check weather allow link location</h3>
	 * <h3 class="zh-CN">检查是否允许连接地址</h3>
	 *
	 * @param root    <span class="en-US">The root path</span>
	 *                <span class="zh-CN">根路径</span>
	 * @param target  <span class="en-US">The target path</span>
	 *                <span class="zh-CN">目标路径</span>
	 * @param header  <span class="en-US">General file header</span>
	 *                <span class="zh-CN">通用文件头</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when check allow link location</span>
	 *                     <span class="zh-CN">执行过程中出错</span>
	 */
	private static boolean allowLinkLocation(final Path root, final Path target, final FileHeader header,
	                                         final ExtractOptions options) throws IOException {
		if (target.equals(root) || !target.startsWith(root)) {
			return !skipUnsafeEntry(options, 0x0000001A0034L, header.getEntryPath());
		}
		try {
			ArchiveFile.validateParentComponents(root, target);
		} catch (ArchiveException e) {
			return !skipUnsafeEntry(options, e.getErrorCode(), header.getEntryPath());
		}

		Path realRoot = root.toRealPath();
		Path current = root;
		for (Path component : root.relativize(target.getParent())) {
			current = current.resolve(component);
			try {
				if (!current.toRealPath().equals(realRoot.resolve(root.relativize(current)))) {
					return !skipUnsafeEntry(options, 0x0000001A003DL, header.getEntryPath());
				}
			} catch (NoSuchFileException e) {
				break;
			}
		}
		return true;
	}

	/**
	 * <h3 class="en-US">Prepare link parent</h3>
	 * <h3 class="zh-CN">准备链接父目录</h3>
	 *
	 * @param root    <span class="en-US">The root path</span>
	 *                <span class="zh-CN">根路径</span>
	 * @param target  <span class="en-US">The target path</span>
	 *                <span class="zh-CN">目标路径</span>
	 * @param header  <span class="en-US">General file header</span>
	 *                <span class="zh-CN">通用文件头</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Prepare result</span>
	 * <span class="zh-CN">准备结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when prepare link parent</span>
	 *                     <span class="zh-CN">执行过程中出错</span>
	 */
	private static boolean prepareLinkParent(final Path root, final Path target, final FileHeader header,
	                                         final ExtractOptions options) throws IOException {
		if (!allowLinkLocation(root, target, header, options)) {
			return false;
		}
		Path parent = target.getParent();
		if (options.isCreateDirectories()) {
			Files.createDirectories(parent);
		} else if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
			throw new ArchiveException(0x0000001A002CL);
		}
		return allowLinkLocation(root, target, header, options);
	}

	/**
	 * <h3 class="en-US">Skip unsafe entry</h3>
	 * <h3 class="zh-CN">跳过不安全条目</h3>
	 *
	 * @param options   <span class="en-US">Extract options</span>
	 *                  <span class="zh-CN">解压选项</span>
	 * @param errorCode <span class="en-US">Error code</span>
	 *                  <span class="zh-CN">错误代码</span>
	 * @param entryPath <span class="en-US">Entry path</span>
	 *                  <span class="zh-CN">条目路径</span>
	 * @return <span class="en-US">Skip flag</span>
	 * <span class="zh-CN">跳过标记</span>
	 * @throws IOException <span class="en-US">Throws the exception</span>
	 *                     <span class="zh-CN">抛出异常</span>
	 */
	private static boolean skipUnsafeEntry(final ExtractOptions options, final long errorCode, final String entryPath)
			throws IOException {
		if (options.getUnsafePolicy() == UnsafePolicy.SKIP) {
			return true;
		}
		throw new UnsafeEntryException(errorCode, entryPath);
	}

	/**
	 * <h3 class="en-US">Verify that the target addresses of the symbolic links also fall within the actual root directory of the extracted files.</h3>
	 * <h3 class="zh-CN">检查软连接目标地址也在真实解压根目录中</h3>
	 *
	 * @param root       <span class="en-US">The root path</span>
	 *                   <span class="zh-CN">根路径</span>
	 * @param parent     <span class="en-US">The parent path</span>
	 *                   <span class="zh-CN">父路径</span>
	 * @param targetPath <span class="en-US">The target path</span>
	 *                   <span class="zh-CN">目标路径</span>
	 * @return <span class="en-US">Check result</span>
	 * <span class="zh-CN">检查结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when convert Path to real path</span>
	 *                     <span class="zh-CN">读取真实路径时出错</span>
	 */
	private static Path resolveSymbolicLinkTarget(final Path root, final Path parent, final Path targetPath)
			throws IOException {
		Path realRoot = root.toRealPath();
		Path current = parent.toRealPath();
		if (!current.startsWith(realRoot)) {
			return null;
		}

		boolean missing = false;
		for (int i = 0; i < targetPath.getNameCount(); i++) {
			Path component = targetPath.getName(i);
			String name = component.toString();

			if (".".equals(name)) {
				continue;
			}
			if ("..".equals(name)) {
				if (missing || current.equals(realRoot)) {
					return null;
				}
				current = current.getParent();
				continue;
			}

			current = current.resolve(component);
			if (missing) {
				continue;
			}
			try {
				Files.readAttributes(current, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			} catch (NoSuchFileException e) {
				missing = true;
				continue;
			}

			try {
				current = current.toRealPath();
			} catch (NoSuchFileException | FileSystemLoopException e) {
				return null;
			}
			if (!current.startsWith(realRoot)) {
				return null;
			}
			if (i + 1 < targetPath.getNameCount() && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
				return null;
			}
		}
		return current;
	}

	/**
	 * <h3 class="en-US">Hard link source path</h3>
	 * <h3 class="zh-CN">硬连接路径</h3>
	 *
	 * @param root    <span class="en-US">The root path</span>
	 *                <span class="zh-CN">根路径</span>
	 * @param target  <span class="en-US">The target path</span>
	 *                <span class="zh-CN">目标路径</span>
	 * @param header  <span class="en-US">File header</span>
	 *                <span class="zh-CN">文件头</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Hard link source path</span>
	 * <span class="zh-CN">硬连接路径</span>
	 * @throws IOException <span class="en-US">If an error occurs when get hard link source path</span>
	 *                     <span class="zh-CN">读取硬连接路径时出错</span>
	 */
	private Path hardLinkSource(final Path root, final Path target, final FileHeader header,
	                            final ExtractOptions options) throws IOException {
		Path relative = readRelativeLinkPath(header.hardLinkTarget(this.options.getCharset()), header, options);
		if (relative == null) {
			return null;
		}

		Path source = target.getParent().resolve(relative).normalize();
		if (source.equals(root) || !source.startsWith(root)) {
			skipUnsafeEntry(options, 0x0000001A0037L, header.getEntryPath());
			return null;
		}
		return source;
	}

	/**
	 * <h3 class="en-US">Create hard link</h3>
	 * <h3 class="zh-CN">创建硬连接</h3>
	 *
	 * @param root    <span class="en-US">The root path</span>
	 *                <span class="zh-CN">根路径</span>
	 * @param target  <span class="en-US">The target path</span>
	 *                <span class="zh-CN">目标路径</span>
	 * @param source  <span class="en-US">Hard link</span>
	 *                <span class="zh-CN">硬连接</span>
	 * @param header  <span class="en-US">File header</span>
	 *                <span class="zh-CN">文件头</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Create result</span>
	 * <span class="zh-CN">操作结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when create hard link</span>
	 *                     <span class="zh-CN">创建硬连接时出错</span>
	 */
	private boolean createHardLink(final Path root, final Path target, final Path source, final FileHeader header,
	                               final ExtractOptions options) throws IOException {
		if (!allowLinkLocation(root, source, header, options) || !prepareLinkParent(root, target, header, options)) {
			return false;
		}
		if (ArchiveFile.existsTarget(target, options.getOverrideMode(),
				header.modifiedInstant(this.zipOptions.getTimeZone(), this.options.isStrict()))) {
			return Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS);
		}
		BasicFileAttributes attrs = Files.readAttributes(source, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
		if (attrs.isSymbolicLink()) {
			return !skipUnsafeEntry(options, 0x0000001A0036L, header.getEntryPath());
		}
		if (!attrs.isRegularFile()) {
			throw new IOException("Hard-link source is not a regular file: " + source);
		}
		return this.publishLink(root, target, source, false, header, options);
	}

	/**
	 * <h3 class="en-US">Extract pending hard links</h3>
	 * <h3 class="zh-CN">释放滞后的硬连接</h3>
	 *
	 * @param root    <span class="en-US">The root path</span>
	 *                <span class="zh-CN">根路径</span>
	 * @param pending <span class="en-US">Pending hard link information</span>
	 *                <span class="zh-CN">滞后释放的硬连接信息</span>
	 * @param options <span class="en-US">Extract options</span>
	 *                <span class="zh-CN">解压选项</span>
	 * @throws IOException <span class="en-US">If an error occurs when create hard link</span>
	 *                     <span class="zh-CN">创建硬连接时出错</span>
	 */
	private void extractPendingHardLinks(final Path root, final Map<Path, GeneralFileHeader> pending,
	                                     final ExtractOptions options) throws IOException {
		Map<Path, Path> unresolved = new HashMap<>();
		Map<Path, Boolean> available = new HashMap<>();

		for (Map.Entry<Path, GeneralFileHeader> entry : pending.entrySet()) {
			Path target = entry.getKey();
			GeneralFileHeader header = entry.getValue();

			try {
				Path source = this.hardLinkSource(root, target, entry.getValue(), options);
				if (source == null
						|| !allowLinkLocation(root, source, header, options)
						|| !allowLinkLocation(root, target, header, options)) {
					available.put(target, false);
					continue;
				}
				if (ArchiveFile.existsTarget(target, options.getOverrideMode(),
						entry.getValue().modifiedInstant(this.zipOptions.getTimeZone(), this.options.isStrict()))) {
					available.put(target, Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS));
				} else {
					unresolved.put(target, source);
				}
			} catch (UnsafeEntryException e) {
				throw e;
			} catch (IOException e) {
				if (!options.isContinueOnError()) {
					throw e;
				}
				available.put(target, false);
			}
		}

		for (Path first : pending.keySet()) {
			Deque<Map.Entry<Path, Path>> chain = new ArrayDeque<>();
			Path current = first;
			Path source;
			while ((source = unresolved.remove(current)) != null) {
				chain.push(Map.entry(current, source));
				current = source;
			}
			if (chain.isEmpty()) {
				continue;
			}

			boolean cycle = pending.containsKey(current) && !available.containsKey(current);
			if (cycle && !options.isContinueOnError()) {
				throw new IOException("Cyclic ZIP hard-link dependency: " + current);
			}

			boolean sourceAvailable = !cycle && available.getOrDefault(current, true);
			while (!chain.isEmpty()) {
				Map.Entry<Path, Path> link = chain.pop();
				Path target = link.getKey();
				if (sourceAvailable) {
					try {
						sourceAvailable = this.createHardLink(
								root, target, link.getValue(), pending.get(target), options);
					} catch (UnsafeEntryException e) {
						throw e;
					} catch (IOException e) {
						if (!options.isContinueOnError()) {
							throw e;
						}
						sourceAvailable = false;
					}
				}
				available.put(target, sourceAvailable);
			}
		}
	}

	/**
	 * <h3 class="en-US">Publish link</h3>
	 * <h3 class="zh-CN">发布连接</h3>
	 *
	 * @param root       <span class="en-US">The root path</span>
	 *                   <span class="zh-CN">根路径</span>
	 * @param target     <span class="en-US">The target path</span>
	 *                   <span class="zh-CN">目标路径</span>
	 * @param linkSource <span class="en-US">Source link</span>
	 *                   <span class="zh-CN">源路径</span>
	 * @param symbolic   <span class="en-US">Symbolic link flag</span>
	 *                   <span class="zh-CN">软连接标记</span>
	 * @param header     <span class="en-US">File header</span>
	 *                   <span class="zh-CN">文件头</span>
	 * @param options    <span class="en-US">Extract options</span>
	 *                   <span class="zh-CN">解压选项</span>
	 * @return <span class="en-US">Create result</span>
	 * <span class="zh-CN">操作结果</span>
	 * @throws IOException <span class="en-US">If an error occurs when publish link</span>
	 *                     <span class="zh-CN">发布连接时出错</span>
	 */
	private boolean publishLink(final Path root, final Path target, final Path linkSource, final boolean symbolic,
	                            final FileHeader header, final ExtractOptions options) throws IOException {
		Instant modified = header.modifiedInstant(this.zipOptions.getTimeZone(),
				this.options.isStrict());

		if (ArchiveFile.existsTarget(target, options.getOverrideMode(), modified)) {
			return symbolic || Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS);
		}

		for (int attempt = 0; attempt < 5; attempt++) {
			Path temporary = target.resolveSibling(".nervousync-link-" + StringUtils.randomString(8));
			try {
				if (symbolic) {
					Files.createSymbolicLink(temporary, linkSource);
				} else {
					Files.createLink(temporary, linkSource);
				}
			} catch (FileAlreadyExistsException e) {
				continue;
			}

			try {
				if (symbolic) {
					EntryMetaData.applyBeforePublish(temporary, header, options, this.options, this.zipOptions);
					EntryMetaData.applyDosAttributes(temporary, header, options);
				}

				if (!allowLinkLocation(root, target, header, options)) {
					return false;
				}
				if (ArchiveFile.existsTarget(target, options.getOverrideMode(), modified)) {
					return symbolic || Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS);
				}

				try {
					temporaryToTarget(temporary, target, options);
				} catch (AccessDeniedException atomicFailure) {
					if (!symbolic || options.getOverrideMode() == OverrideMode.NEVER
							|| !Files.isSymbolicLink(temporary) || !Files.isSymbolicLink(target)) {
						throw atomicFailure;
					}
					try {
						Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
					} catch (IOException replacementFailure) {
						replacementFailure.addSuppressed(atomicFailure);
						throw replacementFailure;
					}
				}
				return true;
			} finally {
				Files.deleteIfExists(temporary);
			}
		}
		throw new IOException("Unable to stage ZIP link: " + target);
	}

	/**
	 * <h3 class="en-US">Write local file to the archive file</h3>
	 * <h3 class="zh-CN">将本地文件写入归档文件</h3>
	 *
	 * @param outputStream    <span class="en-US">Archive file output stream</span>
	 *                        <span class="zh-CN">归档文件输出流</span>
	 * @param localFileHeader <span class="en-US">Local file header</span>
	 *                        <span class="zh-CN">本地文件头</span>
	 * @param charset         <span class="en-US">Charset encoding</span>
	 *                        <span class="zh-CN">字符集</span>
	 * @param zip64Mode       <span class="en-US">Enumeration value of the Zip64</span>
	 *                        <span class="zh-CN">Zip64模式枚举值</span>
	 * @return <span class="en-US">General file header</span>
	 * <span class="zh-CN">通用文件头</span>
	 * @throws IOException <span class="en-US">Data invalid</span>
	 *                     <span class="zh-CN">数据错误</span>
	 */
	private static GeneralFileHeader processFile(final ZipArchiveOutputStream outputStream,
	                                             final LocalFileHeader localFileHeader,
	                                             final Charset charset, final Zip64Mode zip64Mode)
			throws IOException {
		try (InputStream inputStream = FileUtils.loadFile(localFileHeader.getFilePath())) {
			GeneralFileHeader generalFileHeader = toGeneral(localFileHeader, charset);
			processStream(outputStream, inputStream, localFileHeader, generalFileHeader, charset, zip64Mode);
			return generalFileHeader;
		}
	}

	/**
	 * <h3 class="en-US">Write input stream to the archive file</h3>
	 * <h3 class="zh-CN">将输入流中的数据写入归档文件</h3>
	 *
	 * @param outputStream      <span class="en-US">Archive file output stream</span>
	 *                          <span class="zh-CN">归档文件输出流</span>
	 * @param inputStream       <span class="en-US">Input stream</span>
	 *                          <span class="zh-CN">输入流</span>
	 * @param localFileHeader   <span class="en-US">Local file header</span>
	 *                          <span class="zh-CN">本地文件头</span>
	 * @param generalFileHeader <span class="en-US">General file header</span>
	 *                          <span class="zh-CN">通用文件头</span>
	 * @param charset           <span class="en-US">Charset encoding</span>
	 *                          <span class="zh-CN">字符集</span>
	 * @param zip64Mode         <span class="en-US">Enumeration value of the Zip64</span>
	 *                          <span class="zh-CN">Zip64模式枚举值</span>
	 * @throws IOException <span class="en-US">Data invalid</span>
	 *                     <span class="zh-CN">数据错误</span>
	 */
	private static void processStream(final ZipArchiveOutputStream outputStream, final InputStream inputStream,
	                                  final LocalFileHeader localFileHeader, final GeneralFileHeader generalFileHeader,
	                                  final Charset charset, final Zip64Mode zip64Mode) throws IOException {
		byte[] headerBytes = localFileHeader.toByteArray(charset, zip64Mode);
		outputStream.ensureFits(headerBytes.length);
		long diskNumber = outputStream.diskNumber(), offset = outputStream.offset();
		outputStream.writeHeader(headerBytes);
		generalFileHeader.setDiskNumberStart(diskNumber);
		generalFileHeader.setOffsetLocalHeader(offset);
		long copiedLength = inputStream.transferTo(outputStream);
		if (copiedLength != localFileHeader.getCompressedSize()) {
			throw new ArchiveException(0x0000001A0043L);
		}
		outputStream.write(localFileHeader.toDescriptor());
	}

	/**
	 * <h3 class="en-US">Convert local file header to general file header</h3>
	 * <h3 class="zh-CN">转换本地文件头为通用文件头</h3>
	 *
	 * @param fileHeader <span class="en-US">Local file header</span>
	 *                   <span class="zh-CN">本地文件头</span>
	 * @param charset    <span class="en-US">Charset encoding</span>
	 *                   <span class="zh-CN">字符集</span>
	 * @return <span class="en-US">General file header</span>
	 * <span class="zh-CN">通用文件头</span>
	 * @throws IOException <span class="en-US">Data invalid</span>
	 *                     <span class="zh-CN">数据错误</span>
	 */
	private static GeneralFileHeader toGeneral(final LocalFileHeader fileHeader, final Charset charset)
			throws IOException {
		Charset encoding = fileHeader.utf8Encoded() ? StandardCharsets.UTF_8 : charset;
		int nameLength = fileHeader.getEntryPath().getBytes(encoding).length;
		if (nameLength == 0 || nameLength > 0xFFFF) {
			throw new IOException("Invalid ZIP entry name length: " + nameLength);
		}

		List<ExtraDataRecord> centralExtras =
				(fileHeader.getExtraDataRecords() == null)
						? new ArrayList<>()
						: new ArrayList<>(fileHeader.getExtraDataRecords());

		if (fileHeader.getEncryptionInfo() instanceof StrongEncryptionInfo) {
			centralExtras.removeIf(record -> record.getHeaderId() == ZipGlobals.STRONG_ENC_HEADER_ID);
			StrongEncryptionInfo encryptionInfo = (StrongEncryptionInfo) fileHeader.getEncryptionInfo();
			centralExtras.add(new ExtraDataRecord(ZipGlobals.STRONG_ENC_HEADER_ID, encryptionInfo.toExtraData()));
		}

		int extraLength = 0;
		for (ExtraDataRecord record : centralExtras) {
			int length = record.getDataBytes().length;
			if (length > 0xFFFF - extraLength - 4) {
				throw new IOException("ZIP central extra fields exceed 65535 bytes");
			}
			extraLength += 4 + length;
		}

		GeneralFileHeader generalFileHeader = new GeneralFileHeader();
		generalFileHeader.setSignature((int) ZipGlobals.GENERAL_FILE_HEADER_SIGNATURE);

		generalFileHeader.setMadeVersion(fileHeader.getMadeVersion());
		generalFileHeader.setExtractNeeded(fileHeader.getExtractNeeded());
		generalFileHeader.setGeneralPurpose(fileHeader.getGeneralPurpose());
		generalFileHeader.setCompressionMethod(fileHeader.getCompressionMethod());
		generalFileHeader.setLastModifiedTime(fileHeader.getLastModifiedTime());
		generalFileHeader.setLastModifiedDate(fileHeader.getLastModifiedDate());

		generalFileHeader.setCrc32(fileHeader.getCrc32());
		generalFileHeader.setCompressedSize(fileHeader.getCompressedSize());
		generalFileHeader.setUncompressedSize(fileHeader.getUncompressedSize());

		generalFileHeader.setEntryPath(fileHeader.getEntryPath());
		generalFileHeader.setNameLength(nameLength);
		generalFileHeader.setEncryptionInfo(fileHeader.getEncryptionInfo());
		generalFileHeader.setExtraDataRecords(List.copyOf(centralExtras));
		generalFileHeader.setExtraFieldLength(extraLength);

		generalFileHeader.setDiskNumberStart(fileHeader.getDiskNumberStart());
		generalFileHeader.setOffsetLocalHeader(fileHeader.getOffsetLocalHeader());
		generalFileHeader.setExternalFileAttr(fileHeader.getExternalFileAttr());

		if (StringUtils.notBlank(fileHeader.getComment())) {
			generalFileHeader.setFileComment(fileHeader.getComment());
			generalFileHeader.setCommentLength(fileHeader.getComment().getBytes(encoding).length);
		} else {
			generalFileHeader.setFileComment(Globals.DEFAULT_VALUE_STRING);
			generalFileHeader.setCommentLength(0);
		}

		return generalFileHeader;
	}

	/**
	 * <h3 class="en-US">Publish files</h3>
	 * <h3 class="zh-CN">发布文件</h3>
	 *
	 * @param publishFiles    <span class="en-US">File mapping table</span>
	 *                        <span class="zh-CN">文件映射表</span>
	 * @param originalVolumes <span class="en-US">Original volumes path list</span>
	 *                        <span class="zh-CN">原有分卷列表</span>
	 * @param backupDirectory <span class="en-US">Backup directory</span>
	 *                        <span class="zh-CN">备份目录</span>
	 * @throws IOException <span class="en-US">If an error occurs when publish files</span>
	 *                     <span class="zh-CN">发布文件出错</span>
	 */
	private static void publishFiles(final Map<Path, Path> publishFiles, final List<Path> originalVolumes,
	                                 final Path backupDirectory) throws IOException {
		Files.createDirectories(backupDirectory);

		Set<Path> originals = new HashSet<>();
		for (Path original : originalVolumes) {
			originals.add(original.toAbsolutePath().normalize());
		}

		for (Path destination : publishFiles.values()) {
			Path target = destination.toAbsolutePath().normalize();
			if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !originals.contains(target)) {
				throw new FileAlreadyExistsException(target.toString());
			}
		}

		Map<Path, Path> backups = new LinkedHashMap<>();
		List<Path> installed = new ArrayList<>();

		try {
			for (Path original : originals) {
				if (!Files.exists(original, LinkOption.NOFOLLOW_LINKS)) {
					continue;
				}

				Path backup = backupDirectory.resolve(original.getFileName());
				Files.move(original, backup);
				backups.put(original, backup);
			}

			for (Map.Entry<Path, Path> file : publishFiles.entrySet()) {
				Path destination = file.getValue().toAbsolutePath().normalize();
				Files.move(file.getKey(), destination);
				installed.add(destination);
			}
		} catch (IOException | RuntimeException failure) {
			for (int index = installed.size() - 1; index >= 0; index--) {
				try {
					Files.deleteIfExists(installed.get(index));
				} catch (IOException | RuntimeException cleanupFailure) {
					failure.addSuppressed(cleanupFailure);
				}
			}

			for (Map.Entry<Path, Path> backup : backups.entrySet()) {
				try {
					Files.move(backup.getValue(), backup.getKey(), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException | RuntimeException restoreFailure) {
					failure.addSuppressed(restoreFailure);
				}
			}

			throw failure;
		}
	}

	/**
	 * <h3 class="en-US">Process archive data</h3>
	 * <h3 class="zh-CN">处理归档数据</h3>
	 *
	 * @param outputStream <span class="en-US">Output stream</span>
	 *                     <span class="zh-CN">输出流</span>
	 * @throws IOException <span class="en-US">If an error occurs when process archive data</span>
	 *                     <span class="zh-CN">处理归档数据出错</span>
	 */
	private void processArchive(final ZipArchiveOutputStream outputStream) throws IOException {
		Map<String, Integer> entryIndexMap = new HashMap<>();
		int index = 0;
		boolean notModified =
				this.openMode != OpenMode.CREATE && this.newEntries.isEmpty() && this.removeEntries.isEmpty();
		List<GeneralFileHeader> headerList = this.centralDirectory.entryHeaders();
		for (GeneralFileHeader fileHeader : headerList) {
			if (this.removeEntries.contains(fileHeader.getEntryPath())) {
				notModified = false;
				index++;
				continue;
			}
			if (this.newEntries.containsKey(fileHeader.getEntryPath())) {
				notModified = false;
				entryIndexMap.put(fileHeader.getEntryPath(), Globals.DEFAULT_VALUE_INT);
			} else {
				if (entryIndexMap.containsKey(fileHeader.getEntryPath())) {
					switch (this.zipOptions.getDuplicatePolicy()) {
						case FIRST:
							continue;
						case LAST:
							notModified = false;
							entryIndexMap.put(fileHeader.getEntryPath(), index);
							break;
						case REJECT:
							throw new ArchiveException(0x0000001A003FL, fileHeader.getEntryPath());
					}
				} else {
					entryIndexMap.put(fileHeader.getEntryPath(), index);
				}
			}
			index++;
		}

		if (notModified) {
			return;
		}

		Queue<GeneralFileHeader> headerQueue = new ArrayDeque<>();
		for (Map.Entry<String, Integer> entry : entryIndexMap.entrySet()) {
			if (entry.getValue() == Globals.DEFAULT_VALUE_INT) {
				LocalFileHeader localFileHeader = this.newEntries.remove(entry.getKey());
				GeneralFileHeader generalFileHeader =
						processFile(outputStream, localFileHeader, this.options.getCharset(),
								this.zipOptions.getZip64Mode());
				headerQueue.add(generalFileHeader);
			} else {
				GeneralFileHeader generalFileHeader = headerList.get(entry.getValue());
				LocalFileHeader localFileHeader = this.readLocalFileHeader(generalFileHeader);
				this.copyData(outputStream, generalFileHeader, localFileHeader);
				headerQueue.add(generalFileHeader);
			}
		}
		for (Map.Entry<String, LocalFileHeader> entry : this.newEntries.entrySet()) {
			LocalFileHeader localFileHeader = entry.getValue();
			GeneralFileHeader generalFileHeader =
					processFile(outputStream, localFileHeader, this.options.getCharset(),
							this.zipOptions.getZip64Mode());
			headerQueue.add(generalFileHeader);
		}

		this.processCentralDirectory(outputStream, headerQueue, this.zipOptions, true);
	}

	/**
	 * <h3 class="en-US">Copy entry data</h3>
	 * <h3 class="zh-CN">复制条目数据</h3>
	 *
	 * @param outputStream      <span class="en-US">Output stream</span>
	 *                          <span class="zh-CN">输出流</span>
	 * @param generalFileHeader <span class="en-US">General file header</span>
	 *                          <span class="zh-CN">通用文件头</span>
	 * @param localFileHeader   <span class="en-US">Local file header</span>
	 *                          <span class="zh-CN">本地文件头</span>
	 * @throws IOException <span class="en-US">If an error occurs when copy entry data</span>
	 *                     <span class="zh-CN">复制数据过程中出错</span>
	 */
	private void copyData(final ZipArchiveOutputStream outputStream, final GeneralFileHeader generalFileHeader,
	                      final LocalFileHeader localFileHeader) throws IOException {
		try (ZipArchiveInputStream inputStream = this.inputStream.newStream()) {
			inputStream.seek(localFileHeader.getDiskNumberStart(), localFileHeader.getOffsetLocalHeader());

			int headerLength =
					Math.toIntExact(localFileHeader.getOffsetStartOfData() - localFileHeader.getOffsetLocalHeader());

			byte[] headerBytes = new byte[headerLength];
			new DataInputStream(inputStream).readFully(headerBytes);

			outputStream.ensureFits(headerBytes.length);
			long diskNumber = outputStream.diskNumber();
			long offset = outputStream.offset();

			outputStream.writeHeader(headerBytes);
			generalFileHeader.setDiskNumberStart(diskNumber);
			generalFileHeader.setOffsetLocalHeader(offset);

			long copiedLength =
					new BoundedInputStream(inputStream, localFileHeader.getCompressedSize()).transferTo(outputStream);

			if (copiedLength != localFileHeader.getCompressedSize()) {
				throw new ArchiveException(0x0000001A0043L);
			}

			outputStream.write(localFileHeader.toDescriptor());
		}
	}

	/**
	 * <h3 class="en-US">Open strong encryption output stream</h3>
	 * <h3 class="zh-CN">打开强加密输出流</h3>
	 *
	 * @param targetStream <span class="en-US">Output stream</span>
	 *                     <span class="zh-CN">输出流</span>
	 * @param archivePath  <span class="en-US">Archive file path</span>
	 *                     <span class="zh-CN">归档文件地址</span>
	 * @param zipOptions   <span class="en-US">Zip options</span>
	 *                     <span class="zh-CN">Zip 选项</span>
	 * @return <span class="en-US">Strong encryption output stream</span>
	 * <span class="zh-CN">强加密输出流</span>
	 * @throws IOException <span class="en-US">If an error occurs when open stream</span>
	 *                     <span class="zh-CN">操作过程中出错</span>
	 */
	private StrongOutputStream openCentralDirectoryEncryption(final OutputStream targetStream, final String archivePath,
	                                                          final ZipOptions zipOptions) throws IOException {

		StrongAccessMode mode = Objects.requireNonNull(zipOptions.getCentralDirectoryAccessMode(), "centralDirectoryAccessMode");

		if (!mode.usePassword()) {
			return StrongOutputStream.create(targetStream, zipOptions.getCentralDirectoryEncryptionAlgorithm(),
					zipOptions.getCentralDirectoryKeyBitLength(), mode, null,
					zipOptions.getCentralDirectoryRecipients());
		}

		PasswordProvider passwordProvider = this.options.getPasswordProvider();
		PasswordRequest request =
				new PasswordRequest(PasswordPurpose.WRITE_HEADER, archivePath, Globals.DEFAULT_VALUE_STRING, 1);

		char[] password = null;
		byte[] passwordBytes = null;

		try (PasswordCredentials credentials =
				     passwordProvider.credentials(request).orElseThrow(() -> new ArchiveException(0x0000001B004CL, archivePath))) {
			password = credentials.copyPassword();
			passwordBytes = ZipCrypto.encodePassword(password, credentials.isUtf8Encoding());

			return StrongOutputStream.create(targetStream, zipOptions.getCentralDirectoryEncryptionAlgorithm(),
					zipOptions.getCentralDirectoryKeyBitLength(), mode, passwordBytes,
					zipOptions.getCentralDirectoryRecipients());
		} finally {
			RawUtils.clear(password);
			RawUtils.clear(passwordBytes);
		}
	}

	/**
	 * <h3 class="en-US">Process archive data</h3>
	 * <h3 class="zh-CN">处理归档数据</h3>
	 *
	 * @param outputStream <span class="en-US">Output stream</span>
	 *                     <span class="zh-CN">输出流</span>
	 * @param headerQueue  <span class="en-US">General file header queue</span>
	 *                     <span class="zh-CN">通用文件头队列</span>
	 * @throws IOException <span class="en-US">If an error occurs when process archive data</span>
	 *                     <span class="zh-CN">处理归档数据出错</span>
	 */
	private void processCentralDirectory(final ZipArchiveOutputStream outputStream,
	                                     final Queue<GeneralFileHeader> headerQueue,
	                                     final ZipOptions zipOptions, final boolean override) throws IOException {
		final long entryCount = headerQueue.size(), centralDirectoryStart = outputStream.getTotalSize();
		outputStream.beginCentralDirectory();

		//  Process central directory general file headers
		boolean protectionCentralDirectory =
				zipOptions.isCompressCentralDirectory()
						|| zipOptions.getCentralDirectoryEncryptionAlgorithm() != ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_NONE
						|| zipOptions.getCentralDirectoryHashAlgorithm() != ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE;
		OutputStream centralDirectoryOutputStream = outputStream;
		DeflateOutputStream deflateOutputStream = null;
		BZip2OutputStream bZip2OutputStream = null;
		LZMAOutputStream lzmaOutputStream = null;
		XZOutputStream xzOutputStream = null;
		CountingOutputStream countingOutputStream = null;
		StrongOutputStream cryptoOutputStream = null;
		int centralDirectoryCompressionMethod = ZipGlobals.COMP_STORE;
		long centralDirectoryOriginalSize = 0L, compressedSize, uncompressedSize;
		CRC32 crc = null;
		MessageDigest digest = null;
		try {
			if (protectionCentralDirectory) {
				if (zipOptions.getCentralDirectoryEncryptionAlgorithm() != ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_NONE) {
					cryptoOutputStream =
							this.openCentralDirectoryEncryption(centralDirectoryOutputStream,
									outputStream.archivePath(), zipOptions);
					centralDirectoryOutputStream = cryptoOutputStream;
				}
				if (zipOptions.isCompressCentralDirectory()) {
					switch (zipOptions.getAlgorithm()) {
						case STORE:
							break;
						case DEFLATE:
						case DEFLATE64:
							deflateOutputStream = new DeflateOutputStream(centralDirectoryOutputStream,
									zipOptions.getAlgorithm() == CompressionAlgorithm.DEFLATE64,
									zipOptions.getCompressionLevel());
							centralDirectoryOutputStream = deflateOutputStream;
							centralDirectoryCompressionMethod =
									(zipOptions.getAlgorithm() == CompressionAlgorithm.DEFLATE64)
											? ZipGlobals.COMP_DEFLATE64
											: ZipGlobals.COMP_DEFLATE;
							break;
						case BZIP2:
							countingOutputStream = new CountingOutputStream(centralDirectoryOutputStream);
							bZip2OutputStream =
									new BZip2OutputStream(countingOutputStream, Math.max(1, zipOptions.getCompressionLevel()));
							centralDirectoryOutputStream = bZip2OutputStream;
							centralDirectoryCompressionMethod = ZipGlobals.COMP_BZIP2;
							break;
						case LZMA1:
							countingOutputStream = new CountingOutputStream(centralDirectoryOutputStream);
							lzmaOutputStream = new LZMAOutputStream(countingOutputStream, zipOptions.getCompressionLevel());

							centralDirectoryOutputStream = lzmaOutputStream;
							centralDirectoryCompressionMethod = ZipGlobals.COMP_LZMA;
							break;
						case LZMA2:
							countingOutputStream = new CountingOutputStream(centralDirectoryOutputStream);
							xzOutputStream = new XZOutputStream(countingOutputStream, zipOptions.getCompressionLevel());

							centralDirectoryOutputStream = xzOutputStream;
							centralDirectoryCompressionMethod = ZipGlobals.COMP_XZ;
							break;
						default:
							throw new ArchiveException(0x0000001A0021L, zipOptions.getAlgorithm());

					}
				}
			}

			switch (zipOptions.getCentralDirectoryHashAlgorithm()) {
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE:
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_CRC32:
					crc = new CRC32();
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_MD5:
					digest = MessageDigest.getInstance("MD5", BC_PROVIDER);
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA1:
					digest = MessageDigest.getInstance("SHA-1", BC_PROVIDER);
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_RIPEMD160:
					digest = MessageDigest.getInstance("RIPEMD160", BC_PROVIDER);
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA256:
					digest = MessageDigest.getInstance("SHA-256", BC_PROVIDER);
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA384:
					digest = MessageDigest.getInstance("SHA-384", BC_PROVIDER);
					break;
				case ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_SHA512:
					digest = MessageDigest.getInstance("SHA-512", BC_PROVIDER);
					break;
				default:
					throw new ArchiveException(0x0000001A001FL);
			}
		} catch (NoSuchAlgorithmException e) {
			throw new ArchiveException(0x0000001A001FL, e);
		}

		try {
			GeneralFileHeader generalFileHeader = headerQueue.poll();
			while (generalFileHeader != null) {
				byte[] headerBytes =
						generalFileHeader.toByteArray(this.options.getCharset(), zipOptions.getZip64Mode());
				if (centralDirectoryOutputStream == outputStream) {
					outputStream.writeHeader(headerBytes);
				} else {
					centralDirectoryOutputStream.write(headerBytes);
				}
				if (crc != null) {
					crc.update(headerBytes);
				}
				if (digest != null) {
					digest.update(headerBytes);
				}
				centralDirectoryOriginalSize = Math.addExact(centralDirectoryOriginalSize, headerBytes.length);
				generalFileHeader = headerQueue.poll();
			}

			if (deflateOutputStream != null) {
				deflateOutputStream.finish();

				compressedSize = deflateOutputStream.getBytesWritten();
				uncompressedSize = deflateOutputStream.getBytesRead();
			} else if (xzOutputStream != null) {
				xzOutputStream.finish();

				compressedSize = countingOutputStream.getCount();
				uncompressedSize = centralDirectoryOriginalSize;
			} else if (lzmaOutputStream != null) {
				lzmaOutputStream.finish();

				compressedSize = countingOutputStream.getCount();
				uncompressedSize = centralDirectoryOriginalSize;
			} else if (bZip2OutputStream != null) {
				bZip2OutputStream.finish();

				compressedSize = countingOutputStream.getCount();
				uncompressedSize = centralDirectoryOriginalSize;
			} else {
				compressedSize = centralDirectoryOriginalSize;
				uncompressedSize = centralDirectoryOriginalSize;
			}

			if (cryptoOutputStream != null) {
				cryptoOutputStream.finish();
			}
		} finally {
			if (deflateOutputStream != null) {
				deflateOutputStream.release();
			}
		}

		outputStream.endCentralDirectory();

		final long centralDirectorySize = outputStream.getTotalSize() - centralDirectoryStart,
				centralDirectoryStartDisk = outputStream.getCentralDirectoryStartDisk(),
				centralDirectoryOffset = outputStream.getCentralDirectoryOffset();

		Zip64EndCentralDirectory.Protection protection = null;
		if (protectionCentralDirectory) {
			protection = new Zip64EndCentralDirectory.Protection();

			boolean encryptedCentralDirectory = cryptoOutputStream != null;
			protection.setCompressionMethod(centralDirectoryCompressionMethod);
			protection.setAlgorithm(encryptedCentralDirectory
					? zipOptions.getCentralDirectoryEncryptionAlgorithm()
					: ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_NONE);
			protection.setKeyBitLength(encryptedCentralDirectory ? zipOptions.getCentralDirectoryKeyBitLength() : 0);
			protection.setFlags(encryptedCentralDirectory ? cryptoOutputStream.getEncryptionInfo().getFlags() : 0);

			protection.setCompressedSize(compressedSize);
			protection.setUncompressedSize(uncompressedSize);

			protection.setHashAlgorithm(zipOptions.getCentralDirectoryHashAlgorithm());
			if (zipOptions.getCentralDirectoryHashAlgorithm() == ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_NONE) {
				protection.setHashData(new byte[0]);
			} else if (zipOptions.getCentralDirectoryHashAlgorithm() == ZipGlobals.ZIP64_HEADER_HASH_ALGORITHM_CRC32) {
				if (crc == null) {
					throw new ArchiveException(0x0000001A001FL);
				} else {
					protection.setHashData(ByteBuffer.allocate(Integer.BYTES)
							.order(ByteOrder.LITTLE_ENDIAN)
							.putInt((int) crc.getValue())
							.array());
				}
			} else {
				if (digest == null) {
					throw new ArchiveException(0x0000001A001FL);
				}
				protection.setHashData(digest.digest());
			}
		}

		byte[] commentBytes = this.endOfCentralDirectory.getCommentBytes();
		if (commentBytes.length > ZipGlobals.ZIP_16_LIMIT) {
			throw new IOException("ZIP archive comment exceeds 65535 bytes");
		}

		final long endOfCentralDirectoryLength = 22L + commentBytes.length;
		outputStream.ensureFits(endOfCentralDirectoryLength);

		final boolean zip64,
				required = protection != null
						|| outputStream.diskNumber() >= ZipGlobals.ZIP_16_LIMIT
						|| centralDirectoryStartDisk >= ZipGlobals.ZIP_16_LIMIT
						|| outputStream.diskEntries() >= ZipGlobals.ZIP_16_LIMIT
						|| entryCount >= ZipGlobals.ZIP_16_LIMIT
						|| centralDirectorySize >= ZipGlobals.ZIP_64_LIMIT
						|| centralDirectoryOffset >= ZipGlobals.ZIP_64_LIMIT;

		switch (zipOptions.getZip64Mode()) {
			case ALWAYS:
				zip64 = true;
				break;
			case AUTO:
				zip64 = required;
				break;
			case NEVER:
				if (required) {
					throw new IOException("ZIP64 is required, but Zip64Mode is NEVER");
				}
				zip64 = false;
				break;
			default:
				throw new ArchiveException(0x0000001A0044L);
		}

		final boolean transformed = (protection != null && (protection.compressed() || protection.encrypted()));
		Zip64EndCentralDirectory zip64EndCentralDirectory = null;
		byte[] locatorBytes = new byte[0];

		if (zip64) {
			final long length = 56L + (protection == null ? 0L : 28L + protection.getHashData().length);
			outputStream.ensureFits(length);

			final long diskNumber = outputStream.diskNumber(), diskOffset = outputStream.offset();

			int extractNeeded = protection == null ? ZipGlobals.ZIP_64_VERSION : ZipGlobals.ZIP_64_VERSION_2;
			if (protection != null
					&& (protection.getAlgorithm() == ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_BLOWFISH
					|| protection.getAlgorithm() == ZipGlobals.ZIP64_HEADER_ENC_ALGORITHM_TWOFISH)) {
				extractNeeded = 63;
			}
			if (zipOptions.getAlgorithm() == CompressionAlgorithm.LZMA1) {
				extractNeeded = 63;
			}
			int hostSystem;
			if (SystemUtils.isMacOS()) {
				hostSystem = 19;
			} else if (SystemUtils.isUnix()) {
				hostSystem = 3;
			} else {
				hostSystem = 0;
			}

			Zip64EndCentralDirectory.Record record = new Zip64EndCentralDirectory.Record();

			record.setDiskNumber(diskNumber);
			record.setCentralDirectoryStartDisk(centralDirectoryStartDisk);
			record.setCentralDirectoryOffset(centralDirectoryOffset);
			record.setCentralDirectorySize(centralDirectorySize);
			record.setEntriesOnThisDisk(transformed ? 0L : outputStream.diskEntries());
			record.setTotalEntries(entryCount);
			record.setExtractNeeded(extractNeeded);
			record.setMadeVersion((hostSystem << 8) | extractNeeded);
			record.setRecordSize(length - 12L);
			record.setExtensibleDataSector(new byte[0]);

			byte[] recordBytes = record.toByteArray(protection);
			if (recordBytes.length != length) {
				throw new IOException("Unexpected ZIP64 EOCD record length");
			}

			outputStream.write(recordBytes);

			outputStream.ensureFits(20L + endOfCentralDirectoryLength);

			Zip64EndCentralDirectory.Locator locator = new Zip64EndCentralDirectory.Locator();

			locator.setZip64EndRecordDiskNumber(diskNumber);
			locator.setZip64EndRecordOffset(diskOffset);
			locator.setTotalNumberOfDisks(outputStream.diskCount());

			zip64EndCentralDirectory = new Zip64EndCentralDirectory(record, locator);
			zip64EndCentralDirectory.setProtection(protection);

			locatorBytes = locator.toByteArray();
		}

		EndCentralDirectoryRecord endCentralDirectoryRecord = new EndCentralDirectoryRecord();

		endCentralDirectoryRecord.setCommentBytes(commentBytes);
		endCentralDirectoryRecord.setDiskNumber((int) Math.min(outputStream.diskNumber(), ZipGlobals.ZIP_16_LIMIT));
		endCentralDirectoryRecord.setCentralDirectoryStartDisk((int) Math.min(centralDirectoryStartDisk, ZipGlobals.ZIP_16_LIMIT));

		if (transformed) {
			endCentralDirectoryRecord.setEntriesOnThisDisk(0);
			endCentralDirectoryRecord.setTotalEntries(ZipGlobals.ZIP_16_LIMIT);
		} else {
			endCentralDirectoryRecord.setEntriesOnThisDisk((int) Math.min(outputStream.diskEntries(), ZipGlobals.ZIP_16_LIMIT));
			endCentralDirectoryRecord.setTotalEntries((int) Math.min(entryCount, ZipGlobals.ZIP_16_LIMIT));
		}

		endCentralDirectoryRecord.setCentralDirectorySize(Math.min(centralDirectorySize, ZipGlobals.ZIP_64_LIMIT));
		endCentralDirectoryRecord.setCentralDirectoryOffset(Math.min(centralDirectoryOffset, ZipGlobals.ZIP_64_LIMIT));

		outputStream.write(RawUtils.join(locatorBytes, endCentralDirectoryRecord.toByteArray()));

		if (override) {
			this.zip64EndCentralDirectory = zip64EndCentralDirectory;
			this.endOfCentralDirectory = endCentralDirectoryRecord;
		}
	}

	/**
	 * <h3 class="en-US">Close pending writers</h3>
	 * <h3 class="zh-CN">关闭处理中的写入器</h3>
	 *
	 * @throws IOException <span class="en-US">If an error occurs when close writers</span>
	 *                     <span class="zh-CN">关闭写入器时出错</span>
	 */
	private void closePendingWriters() throws IOException {
		IOException failure = null;
		for (ZipEntryResourceWriter writer : List.copyOf(this.registerWriters.values())) {
			try {
				writer.abort();
				writer.close();
			} catch (IOException | RuntimeException e) {
				IOException ex = (e instanceof IOException) ? (IOException) e : new IOException(e);
				if (failure == null) {
					failure = ex;
				} else {
					failure.addSuppressed(ex);
				}
			}
		}

		if (failure != null) {
			throw failure;
		}

		this.registerWriters.clear();
	}

	/**
	 * <h3 class="en-US">Delete temporary workspace</h3>
	 * <h3 class="zh-CN">删除临时工作区</h3>
	 *
	 * @throws IOException <span class="en-US">If an error occurs when delete workspace</span>
	 *                     <span class="zh-CN">删除工作区时出错</span>
	 */
	private void deleteWorkspace() throws IOException {
		Path expectedParent =
				Path.of(this.filePath).toAbsolutePath().normalize().getParent();
		this.deleteWorkspace(this.tempDirectory, expectedParent);
		this.tempDirectory = null;
	}

	/**
	 * <h3 class="en-US">Delete temporary workspace</h3>
	 * <h3 class="zh-CN">删除临时工作区</h3>
	 *
	 * @throws IOException <span class="en-US">If an error occurs when delete workspace</span>
	 *                     <span class="zh-CN">删除工作区时出错</span>
	 */
	private void deleteWorkspace(final Path tempDirectory, final Path expectedParent) throws IOException {
		if (this.preserveWorkspace || tempDirectory == null) {
			return;
		}

		Path root = tempDirectory.toAbsolutePath().normalize();

		if (!Objects.equals(root.getParent(), expectedParent)
				|| !root.getFileName().toString().startsWith(".nervousync-zip-")) {
			throw new IOException("Unexpected ZIP workspace: " + root);
		}

		if (Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
			Files.walkFileTree(root, new TemporaryFileVisitor());
		}
	}

	private static final class TemporaryFileVisitor extends SimpleFileVisitor<Path> {

		@Override
		@Nonnull
		public FileVisitResult visitFile(@Nonnull Path file, @Nonnull BasicFileAttributes attributes)
				throws IOException {
			Files.delete(file);
			return FileVisitResult.CONTINUE;
		}

		@Override
		@Nonnull
		public FileVisitResult postVisitDirectory(@Nonnull Path directory, IOException failure)
				throws IOException {
			if (failure != null) {
				throw failure;
			}

			Files.delete(directory);
			return FileVisitResult.CONTINUE;
		}
	}

	/**
	 * <h2 class="en-US">Unsafe entry exception</h2>
	 * <h2 class="zh-CN">不安全条目异常</h2>
	 *
	 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
	 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
	 */
	private static final class UnsafeEntryException extends ArchiveException {

		/**
		 * <span class="en-US">Serial version UID</span>
		 * <span class="zh-CN">序列化UID</span>
		 */
		private static final long serialVersionUID = -8417418182954396703L;

		/**
		 * <h3 class="en-US">Private constructor method for the unsafe entry exception</h3>
		 * <h3 class="zh-CN">不安全条目异常的私有构造方法</h3>
		 *
		 * @param errorCode <span class="en-US">Error identified code</span>
		 *                  <span class="zh-CN">错误识别代码</span>
		 * @param entryPath <span class="en-US">Entry path</span>
		 *                  <span class="zh-CN">条目路径</span>
		 */
		private UnsafeEntryException(long errorCode, String entryPath) {
			super(errorCode, entryPath);
		}
	}

	private enum SessionState {
		ACTIVE, COMMITING, COMMITTED, ROLLED_BACK, FAILED, CLOSED
	}
}
