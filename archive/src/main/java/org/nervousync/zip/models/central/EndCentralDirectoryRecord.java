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
 * The type End central directory record.
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Nov 28, 2017 16:34:55 $
 */
public final class EndCentralDirectoryRecord {

	/**
	 * <span class="en-US">Signature</span>
	 * <span class="zh-CN">ZIP 记录签名</span>
	 */
	private long signature;
	/**
	 * <span class="en-US">Index of this disk</span>
	 * <span class="zh-CN">当前分卷编号</span>
	 */
	private int indexOfThisDisk;
	/**
	 * <span class="en-US">Index of this disk start of central directory</span>
	 * <span class="zh-CN">中央目录起始分卷编号</span>
	 */
	private int indexOfThisDiskStartOfCentralDirectory;
	/**
	 * <span class="en-US">Total of entries in central directory on this disk</span>
	 * <span class="zh-CN">当前分卷中的中央目录条目数</span>
	 */
	private int totalOfEntriesInCentralDirectoryOnThisDisk;
	/**
	 * <span class="en-US">Total number of central directory entries</span>
	 * <span class="zh-CN">中央目录中的条目总数</span>
	 */
	private int totalOfEntriesInCentralDirectory;
	/**
	 * <span class="en-US">Size of central directory</span>
	 * <span class="zh-CN">中央目录字节数</span>
	 */
	private long sizeOfCentralDirectory;
	/**
	 * <span class="en-US">Byte offset of the central directory</span>
	 * <span class="zh-CN">中央目录起始偏移量</span>
	 */
	private long offsetOfStartOfCentralDirectory;
	/**
	 * <span class="en-US">Comment length</span>
	 * <span class="zh-CN">注释字节数</span>
	 */
	private int commentLength;
	/**
	 * <span class="en-US">Comment bytes</span>
	 * <span class="zh-CN">原始注释字节</span>
	 */
	private byte[] commentBytes;

	/**
	 * Instantiates a new End central directory record.
	 */
	public EndCentralDirectoryRecord() {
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
	 * Gets index of this disk.
	 *
	 * @return the indexOfThisDisk
	 */
	public int getIndexOfThisDisk() {
		return this.indexOfThisDisk;
	}

	/**
	 * Sets index of this disk.
	 *
	 * @param indexOfThisDisk the indexOfThisDisk to set
	 */
	public void setIndexOfThisDisk(final int indexOfThisDisk) {
		this.indexOfThisDisk = indexOfThisDisk;
	}

	/**
	 * Gets index of this disk start of central directory.
	 *
	 * @return the indexOfThisDiskStartOfCentralDirectory
	 */
	public int getIndexOfThisDiskStartOfCentralDirectory() {
		return this.indexOfThisDiskStartOfCentralDirectory;
	}

	/**
	 * Sets index of this disk start of central directory.
	 *
	 * @param indexOfThisDiskStartOfCentralDirectory the indexOfThisDiskStartOfCentralDirectory to set
	 */
	public void setIndexOfThisDiskStartOfCentralDirectory(final int indexOfThisDiskStartOfCentralDirectory) {
		this.indexOfThisDiskStartOfCentralDirectory = indexOfThisDiskStartOfCentralDirectory;
	}

	/**
	 * Gets total of entries in the central directory on this disk.
	 *
	 * @return the totalOfEntriesInCentralDirectoryOnThisDisk
	 */
	public int getTotalOfEntriesInCentralDirectoryOnThisDisk() {
		return this.totalOfEntriesInCentralDirectoryOnThisDisk;
	}

	/**
	 * Sets total of entries in central directory on this disk.
	 *
	 * @param totalOfEntriesInCentralDirectoryOnThisDisk the totalOfEntriesInCentralDirectoryOnThisDisk to set
	 */
	public void setTotalOfEntriesInCentralDirectoryOnThisDisk(final int totalOfEntriesInCentralDirectoryOnThisDisk) {
		this.totalOfEntriesInCentralDirectoryOnThisDisk = totalOfEntriesInCentralDirectoryOnThisDisk;
	}

	/**
	 * Gets total of entries in central directory.
	 *
	 * @return the totalOfEntriesInCentralDirectory
	 */
	public int getTotalOfEntriesInCentralDirectory() {
		return this.totalOfEntriesInCentralDirectory;
	}

	/**
	 * Sets total of entries in central directory.
	 *
	 * @param totalOfEntriesInCentralDirectory the totalOfEntriesInCentralDirectory to set
	 */
	public void setTotalOfEntriesInCentralDirectory(final int totalOfEntriesInCentralDirectory) {
		this.totalOfEntriesInCentralDirectory = totalOfEntriesInCentralDirectory;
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
	 * Gets offset of start of central directory.
	 *
	 * @return the offsetOfStartOfCentralDirectory
	 */
	public long getOffsetOfStartOfCentralDirectory() {
		return this.offsetOfStartOfCentralDirectory;
	}

	/**
	 * Sets offset of start of central directory.
	 *
	 * @param offsetOfStartOfCentralDirectory the offsetOfStartOfCentralDirectory to set
	 */
	public void setOffsetOfStartOfCentralDirectory(final long offsetOfStartOfCentralDirectory) {
		this.offsetOfStartOfCentralDirectory = offsetOfStartOfCentralDirectory;
	}

	/**
	 * Gets comment length.
	 *
	 * @return the commentLength
	 */
	public int getCommentLength() {
		return this.commentLength;
	}

	/**
	 * Sets comment length.
	 *
	 * @param commentLength the commentLength to set
	 */
	public void setCommentLength(final int commentLength) {
		this.commentLength = commentLength;
	}

	/**
	 * Get comment bytes byte [ ].
	 *
	 * @return the commentBytes
	 */
	public byte[] getCommentBytes() {
		return this.commentBytes == null ? new byte[0] : this.commentBytes.clone();
	}

	/**
	 * Sets comment bytes.
	 *
	 * @param commentBytes the commentBytes to set
	 */
	public void setCommentBytes(final byte[] commentBytes) {
		this.commentBytes = commentBytes == null ? new byte[0] : commentBytes.clone();
	}
}
