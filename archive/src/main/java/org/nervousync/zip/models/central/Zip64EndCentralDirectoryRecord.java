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
package org.nervousync.zip.models.central;

/**
 * The type Zip64 end central directory record.
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Nov 28, 2017 16:28:52 $
 */
public final class Zip64EndCentralDirectoryRecord {

	/**
	 * <span class="en-US">Signature</span>
	 * <span class="zh-CN">ZIP 记录签名</span>
	 */
	private long signature;
	/**
	 * <span class="en-US">Record length in bytes</span>
	 * <span class="zh-CN">记录长度（字节）</span>
	 */
	private long recordSize;
	/**
	 * <span class="en-US">ZIP version and host system used to create the entry</span>
	 * <span class="zh-CN">创建归档所用的 ZIP 版本字段</span>
	 */
	private int madeVersion;
	/**
	 * <span class="en-US">Minimum ZIP version needed to extract this entry</span>
	 * <span class="zh-CN">解压所需的最低 ZIP 版本</span>
	 */
	private int extractNeeded;
	/**
	 * <span class="en-US">Index</span>
	 * <span class="zh-CN">记录索引或分卷编号</span>
	 */
	private long index;
	/**
	 * <span class="en-US">Start of central directory</span>
	 * <span class="zh-CN">中央目录起始分卷</span>
	 */
	private long startOfCentralDirectory;
	/**
	 * <span class="en-US">Total entries in central directory on this disk</span>
	 * <span class="zh-CN">本分卷中的中央目录条目数</span>
	 */
	private long totalEntriesInCentralDirectoryOnThisDisk;
	/**
	 * <span class="en-US">Total entries in central directory</span>
	 * <span class="zh-CN">中央目录条目总数</span>
	 */
	private long totalEntriesInCentralDirectory;
	/**
	 * <span class="en-US">Size of central directory</span>
	 * <span class="zh-CN">中央目录字节数</span>
	 */
	private long sizeOfCentralDirectory;
	/**
	 * <span class="en-US">Central directory offset relative to its starting disk</span>
	 * <span class="zh-CN">中央目录相对于其起始分卷的偏移量</span>
	 */
	private long offsetStartCenDirWRTStartDiskNo;
	/**
	 * <span class="en-US">Extensible data sector</span>
	 * <span class="zh-CN">ZIP64 可扩展数据区</span>
	 */
	private byte[] extensibleDataSector;

	/**
	 * Instantiates a new Zip64 end central directory record.
	 */
	public Zip64EndCentralDirectoryRecord() {
	}

	/**
	 * Gets signature.
	 *
	 * @return the signature
	 */
	public long getSignature() {
		return this.signature;
	}

	/**
	 * Sets signature.
	 *
	 * @param signature the signature to set
	 */
	public void setSignature(final long signature) {
		this.signature = signature;
	}

	/**
	 * Gets record size.
	 *
	 * @return the recordSize
	 */
	public long getRecordSize() {
		return this.recordSize;
	}

	/**
	 * Sets record size.
	 *
	 * @param recordSize the recordSize to set
	 */
	public void setRecordSize(final long recordSize) {
		this.recordSize = recordSize;
	}

	/**
	 * Gets the made version.
	 *
	 * @return the madeVersion
	 */
	public int getMadeVersion() {
		return this.madeVersion;
	}

	/**
	 * Sets made version.
	 *
	 * @param madeVersion the madeVersion to set
	 */
	public void setMadeVersion(final int madeVersion) {
		this.madeVersion = madeVersion;
	}

	/**
	 * Gets extract needed.
	 *
	 * @return the extractNeeded
	 */
	public int getExtractNeeded() {
		return this.extractNeeded;
	}

	/**
	 * Sets extract needed.
	 *
	 * @param extractNeeded the extractNeeded to set
	 */
	public void setExtractNeeded(final int extractNeeded) {
		this.extractNeeded = extractNeeded;
	}

	/**
	 * Gets index.
	 *
	 * @return the index
	 */
	public long getIndex() {
		return this.index;
	}

	/**
	 * Sets index.
	 *
	 * @param index the index to set
	 */
	public void setIndex(final long index) {
		this.index = index;
	}

	/**
	 * Gets start of central directory.
	 *
	 * @return the startOfCentralDirectory
	 */
	public long getStartOfCentralDirectory() {
		return this.startOfCentralDirectory;
	}

	/**
	 * Sets start of central directory.
	 *
	 * @param startOfCentralDirectory the startOfCentralDirectory to set
	 */
	public void setStartOfCentralDirectory(final long startOfCentralDirectory) {
		this.startOfCentralDirectory = startOfCentralDirectory;
	}

	/**
	 * Gets total entries in the central directory on this disk.
	 *
	 * @return the totalEntriesInCentralDirectoryOnThisDisk
	 */
	public long getTotalEntriesInCentralDirectoryOnThisDisk() {
		return this.totalEntriesInCentralDirectoryOnThisDisk;
	}

	/**
	 * Sets total entries in central directory on this disk.
	 *
	 * @param totalEntriesInCentralDirectoryOnThisDisk the totalEntriesInCentralDirectoryOnThisDisk to set
	 */
	public void setTotalEntriesInCentralDirectoryOnThisDisk(final long totalEntriesInCentralDirectoryOnThisDisk) {
		this.totalEntriesInCentralDirectoryOnThisDisk = totalEntriesInCentralDirectoryOnThisDisk;
	}

	/**
	 * Gets total entries in central directory.
	 *
	 * @return the totalEntriesInCentralDirectory
	 */
	public long getTotalEntriesInCentralDirectory() {
		return this.totalEntriesInCentralDirectory;
	}

	/**
	 * Sets total entries in central directory.
	 *
	 * @param totalEntriesInCentralDirectory the totalEntriesInCentralDirectory to set
	 */
	public void setTotalEntriesInCentralDirectory(final long totalEntriesInCentralDirectory) {
		this.totalEntriesInCentralDirectory = totalEntriesInCentralDirectory;
	}

	/**
	 * Gets size of central directory.
	 *
	 * @return the sizeOfCentralDirectory
	 */
	public long getSizeOfCentralDirectory() {
		return this.sizeOfCentralDirectory;
	}

	/**
	 * Sets size of central directory.
	 *
	 * @param sizeOfCentralDirectory the sizeOfCentralDirectory to set
	 */
	public void setSizeOfCentralDirectory(final long sizeOfCentralDirectory) {
		this.sizeOfCentralDirectory = sizeOfCentralDirectory;
	}

	/**
	 * Gets offset start cen dir wrt start disk no.
	 *
	 * @return the offset Start Central Directory WRT Start Disk No.
	 */
	public long getOffsetStartCenDirWRTStartDiskNo() {
		return this.offsetStartCenDirWRTStartDiskNo;
	}

	/**
	 * Sets offset start cen dir wrt start disk no.
	 *
	 * @param offsetStartCenDirWRTStartDiskNo the offset Start Central Directory WRT Start Disk No. to set
	 */
	public void setOffsetStartCenDirWRTStartDiskNo(final long offsetStartCenDirWRTStartDiskNo) {
		this.offsetStartCenDirWRTStartDiskNo = offsetStartCenDirWRTStartDiskNo;
	}

	/**
	 * Get extensible data sector byte [ ].
	 *
	 * @return the extensibleDataSector
	 */
	public byte[] getExtensibleDataSector() {
		return this.extensibleDataSector == null ? new byte[0] : this.extensibleDataSector.clone();
	}

	/**
	 * Sets extensible data sector.
	 *
	 * @param extensibleDataSector the extensibleDataSector to set
	 */
	public void setExtensibleDataSector(final byte[] extensibleDataSector) {
		this.extensibleDataSector = extensibleDataSector == null ? new byte[0] : extensibleDataSector.clone();
	}
}
